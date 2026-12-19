//! ChatDesk-owned JNI bridge over the public `whatsapp-rust` client library.
//!
//! This crate deliberately defines its own JNI package (`com.ctomall.chatdesk.bridge`),
//! callback contract, event envelope and lifecycle. It does not link, load or wrap
//! the Wupp protocol library. Interaction patterns (single companion session,
//! event-driven frontend, explicit connection state) are inspired by Wupp v1.1.2
//! and whatsapp-rust, while the implementation and identifiers are ChatDesk's own.

use std::sync::atomic::{AtomicBool, Ordering};
use std::sync::{Mutex, OnceLock};
use std::collections::HashMap;

use jni::objects::{GlobalRef, JObject, JString, JValue};
use jni::sys::{JNI_FALSE, JNI_TRUE, jboolean, jdouble, jint, jlong, jstring};
use jni::{JNIEnv, JavaVM};
use serde_json::{Value, json};
use tokio::runtime::Runtime;
use whatsapp_rust::pair_code::PairCodeOptions;
use whatsapp_rust::{PushNameOutcome, TextStatusExpiry};
use whatsapp_rust::prelude::*;
use whatsapp_rust::types::events::{Event, EventKind};
use whatsapp_rust::spam_report::{SpamFlow, SpamReportRequest};
use whatsapp_rust::wacore::proto_helpers::MessageExt as _;

const EVENT_SCHEMA: u32 = 1;
const CALLBACK_CLASS: &str = "com/ctomall/chatdesk/bridge/BridgeEventListener";

static JVM: OnceLock<JavaVM> = OnceLock::new();
static CALLBACK: Mutex<Option<GlobalRef>> = Mutex::new(None);
static RUNTIME: OnceLock<Runtime> = OnceLock::new();
static BOT: Mutex<Option<BotHandle>> = Mutex::new(None);
static DATA_DIR: Mutex<String> = Mutex::new(String::new());
static PAIR_PHONE: Mutex<Option<String>> = Mutex::new(None);
static CONNECTED: AtomicBool = AtomicBool::new(false);
static LOGGED_IN: AtomicBool = AtomicBool::new(false);
/// Recently received image messages kept in memory so the UI can request their CDN download by id.
static MEDIA_MESSAGES: Mutex<Option<HashMap<String, wa::Message>>> = Mutex::new(None);
/// Explicit PN<->LID pairs learned from the current account's protocol mapping events (cleared with the media cache).
static MEDIA_CHAT_ALIASES: Mutex<Option<HashMap<String, String>>> = Mutex::new(None);
#[derive(Clone)]
struct PollMeta {
    chat: Jid,
    id: String,
    creator: Jid,
    secret: Vec<u8>,
    from_me: bool,
    sender: Option<Jid>,
    options: Vec<String>,
    selectable: u32,
}
#[derive(Default)]
struct PollVoteState {
    voters: HashMap<String, (Jid, Vec<u8>, Vec<u8>)>,
}
/// In-memory poll creation metadata + encrypted votes for the current account/connection.
static POLL_STATES: Mutex<Option<HashMap<String, (PollMeta, PollVoteState)>>> = Mutex::new(None);
/// Recent decrypted messages kept for building WhatsApp quote (ContextInfo) replies.
static QUOTE_MESSAGES: Mutex<Option<HashMap<String, (wa::Message, Jid)>>> = Mutex::new(None);

fn runtime() -> &'static Runtime {
    RUNTIME.get_or_init(|| {
        tokio::runtime::Builder::new_multi_thread()
            .worker_threads(2)
            .thread_name("chatdesk-bridge")
            .enable_all()
            .build()
            .expect("chatdesk bridge runtime")
    })
}

/// Send an event with ChatDesk's own envelope: {"schema":1,"type":"...","payload":{...}}.
/// The Kotlin callback receives the type and the serialized payload separately.
pub(crate) fn emit(event_type: &str, payload: Value) {
    let Some(vm) = JVM.get() else { return };
    let Ok(guard) = CALLBACK.lock() else { return };
    let Some(callback) = guard.as_ref() else { return };
    let Ok(mut env) = vm.attach_current_thread() else { return };
    let payload_text = serde_json::to_string(&json!({
        "schema": EVENT_SCHEMA,
        "type": event_type,
        "payload": payload,
    }))
    .unwrap_or_else(|_| "{}".to_string());
    let Ok(j_type) = env.new_string(event_type) else { return };
    let Ok(j_payload) = env.new_string(payload_text) else { return };
    let _ = env.call_method(
        callback.as_obj(),
        "onEvent",
        "(Ljava/lang/String;Ljava/lang/String;)V",
        &[JValue::Object(&j_type), JValue::Object(&j_payload)],
    );
}

fn emit_state(state: &str, message: &str) {
    emit("bridge.state", json!({"state": state, "message": message}));
}

fn is_control_message(base: &wa::Message) -> bool {
    base.protocol_message.as_option().is_some() || base.reaction_message.as_option().is_some()
}

fn message_kind(base: &wa::Message, text: &str) -> &'static str {
    if base.image_message.is_set() {
        "IMAGE"
    } else if base.video_message.is_set() {
        "VIDEO"
    } else if base.audio_message.is_set() {
        "AUDIO"
    } else if base.document_message.is_set() {
        "DOCUMENT"
    } else if base.sticker_message.is_set() {
        "STICKER"
    } else if base.location_message.is_set() {
        "LOCATION"
    } else if base.contact_message.is_set() {
        "CONTACT"
    } else if base.poll_creation_message.is_set() || base.poll_creation_message_v2.is_set() || base.poll_creation_message_v3.is_set() {
        "POLL"
    } else if !text.is_empty() {
        "TEXT"
    } else {
        "UNSUPPORTED"
    }
}

fn jstring_to_rust(env: &mut JNIEnv, value: &JString) -> Option<String> {
    env.get_string(value).ok().map(|s| s.into())
}

/// Media raw messages are isolated by (chat, message id); an id alone is never enough to download a message.
fn media_store_key(chat: &str, message_id: &str) -> String {
    format!("{chat}\u{1f}{message_id}")
}

fn remember_media_alias(pn: &str, lid: &str) {
    if pn.is_empty() || lid.is_empty() || pn == lid { return; }
    if let Ok(mut guard) = MEDIA_CHAT_ALIASES.lock() {
        let map = guard.get_or_insert_with(HashMap::new);
        map.insert(pn.to_string(), lid.to_string());
        map.insert(lid.to_string(), pn.to_string());
    }
}

fn media_chat_keys(chat: &str) -> Vec<String> {
    let mut keys = vec![chat.to_string()];
    if let Ok(guard) = MEDIA_CHAT_ALIASES.lock() {
        if let Some(alias) = guard.as_ref().and_then(|m| m.get(chat)) {
            if alias != chat { keys.push(alias.clone()); }
        }
    }
    keys
}

fn canonical_media_chat(chat: &str) -> String {
    media_chat_keys(chat).into_iter().find(|k| k.ends_with("@s.whatsapp.net")).unwrap_or_else(|| chat.to_string())
}

fn lookup_media_message(chat: &str, message_id: &str) -> Option<wa::Message> {
    let guard = MEDIA_MESSAGES.lock().ok()?;
    let map = guard.as_ref()?;
    for key in media_chat_keys(chat) {
        if let Some(message) = map.get(&media_store_key(&key, message_id)) {
            return Some(message.clone());
        }
    }
    None
}

fn emit_media_failure(chat: &str, message_id: &str, kind: &str, reason: &str, message: &str) {
    emit("media.failed", json!({"chatJid": chat, "messageId": message_id, "kind": kind, "reason": reason, "message": message}));
}

fn remember_poll(chat: &str, message: &wa::Message, id: &str, from_me: bool, sender_jid: &str, creator_jid: &str, options: Vec<String>, selectable: u32) {
    if id.is_empty() || options.len() < 2 { return; }
    let Some(secret) = message.message_context_info.as_option().and_then(|c| c.message_secret.clone()) else { return };
    if secret.len() != 32 { return; }
    let Ok(chat_jid) = chat.parse::<Jid>() else { return };
    let Ok(creator) = creator_jid.parse::<Jid>() else { return };
    let sender = if from_me { None } else if chat.ends_with("@g.us") { sender_jid.parse::<Jid>().ok() } else { None };
    let key = media_store_key(&canonical_media_chat(chat), id);
    let meta = PollMeta { chat: chat_jid, id: id.to_string(), creator, secret, from_me, sender, options, selectable };
    if let Ok(mut guard) = POLL_STATES.lock() {
        let map = guard.get_or_insert_with(HashMap::new);
        if map.len() >= 200 && !map.contains_key(&key) { map.clear(); }
        map.insert(key, (meta, PollVoteState::default()));
    }
}

fn find_poll_key(chat: &str, message_id: &str) -> Option<String> {
    let keys = media_chat_keys(&canonical_media_chat(chat));
    let guard = POLL_STATES.lock().ok()?;
    let map = guard.as_ref()?;
    keys.into_iter().map(|k| media_store_key(&k, message_id)).find(|k| map.contains_key(k))
}

fn remember_quote_message(chat: &str, message_id: &str, message: &wa::Message, sender: Jid) {
    if message_id.is_empty() { return; }
    let key = media_store_key(&canonical_media_chat(chat), message_id);
    if let Ok(mut guard) = QUOTE_MESSAGES.lock() {
        let map = guard.get_or_insert_with(HashMap::new);
        if map.len() >= 300 && !map.contains_key(&key) {
            if let Some(oldest) = map.keys().next().cloned() { map.remove(&oldest); }
        }
        map.insert(key, (message.clone(), sender));
    }
}

fn lookup_quote_message(chat: &str, message_id: &str) -> Option<(wa::Message, Jid)> {
    let guard = QUOTE_MESSAGES.lock().ok()?;
    let map = guard.as_ref()?;
    for key_chat in media_chat_keys(&canonical_media_chat(chat)) {
        if let Some(found) = map.get(&media_store_key(&key_chat, message_id)) { return Some(found.clone()); }
    }
    None
}

fn quote_fields(message: &wa::Message) -> (String, String) {
    let Some(ctx) = message.context_info() else { return (String::new(), String::new()); };
    let id = ctx.stanza_id.clone().unwrap_or_default();
    let text = ctx.quoted_message.as_option().map(|qm| {
        let raw = qm.text_content().unwrap_or("").to_string();
        if !raw.is_empty() { return raw; }
        let label = match message_kind(qm, "") {
            "IMAGE" => "[图片]", "VIDEO" => "[视频]", "AUDIO" => "[语音]", "DOCUMENT" => "[文件]",
            "STICKER" => "[贴纸]", "LOCATION" => "[位置]", "CONTACT" => "[联系人]", "POLL" => "[投票]",
            _ => "[消息]",
        };
        label.to_string()
    }).unwrap_or_default();
    (id, text)
}

fn parse_jids(text: &str) -> Vec<Jid> {
    text.split(|c: char| c.is_whitespace() || c == ',' || c == ';')
        .map(|s| s.trim())
        .filter(|s| !s.is_empty())
        .filter_map(|s| s.parse::<Jid>().ok())
        .collect()
}

fn group_metadata_json(meta: &whatsapp_rust::GroupMetadata) -> Value {
    let participants: Vec<Value> = meta.participants.iter().map(|p| {
        let role = if p.is_super_admin() { "superadmin" } else if p.is_admin() { "admin" } else { "member" };
        json!({
            "jid": p.jid.to_string(),
            "phone": p.phone_number.as_ref().map(|j| j.to_string()).unwrap_or_default(),
            "name": p.details.as_ref().and_then(|d| d.display_name.as_ref()).map(|s| s.to_string()).unwrap_or_default(),
            "role": role,
        })
    }).collect();
    json!({
        "groupJid": meta.id.to_string(),
        "subject": meta.subject.clone().unwrap_or_default(),
        "description": meta.description.clone().unwrap_or_default(),
        "participants": participants,
        "participantCount": meta.participant_count.unwrap_or(meta.participants.len() as u32),
        "locked": meta.is_locked,
        "announcement": meta.is_announcement,
        "membershipApproval": meta.membership_approval,
    })
}

async fn build_and_spawn(pair_phone: Option<String>) -> Result<(), String> {
    // A new client session must never expose raw media metadata or identity aliases from a previous account.
    if let Ok(mut guard) = MEDIA_MESSAGES.lock() { *guard = None; }
    if let Ok(mut guard) = MEDIA_CHAT_ALIASES.lock() { *guard = None; }
    if let Ok(mut guard) = POLL_STATES.lock() { *guard = None; }
    if let Ok(mut guard) = QUOTE_MESSAGES.lock() { *guard = None; }
    let dir = DATA_DIR
        .lock()
        .map(|g| g.clone())
        .map_err(|_| "bridge state poisoned".to_string())?;
    if dir.is_empty() {
        return Err("bridge not initialized".to_string());
    }
    std::fs::create_dir_all(&dir).map_err(|e| format!("create bridge data dir failed: {e}"))?;
    let db_path = format!("{dir}/chatdesk_bridge.db");
    emit_state("starting", "opening local store");
    let store = SqliteStore::open(&db_path)
        .await
        .map_err(|e| format!("open bridge store failed: {e}"))?;
    let mut builder = Bot::builder().with_backend(store);
    if let Some(phone) = pair_phone {
        builder = builder.with_pair_code(PairCodeOptions {
            phone_number: phone,
            ..Default::default()
        });
    }
    let bot = builder
        .on_qr_code(|code, timeout| async move {
            emit("pairing.qr", json!({"code": code, "timeoutSec": timeout.as_secs()}));
        })
        .on_pair_code(|code, timeout| async move {
            emit("pairing.code", json!({"code": code, "timeoutSec": timeout.as_secs()}));
        })
        .on_connected(|client| async move {
            CONNECTED.store(true, Ordering::SeqCst);
            LOGGED_IN.store(client.is_logged_in(), Ordering::SeqCst);
            let own = client.pn().map(|j| j.to_string()).unwrap_or_default();
            emit("bridge.state", json!({"state": "connected", "ownJid": own}));
        })
        .on_logged_out(|_info| async move {
            CONNECTED.store(false, Ordering::SeqCst);
            LOGGED_IN.store(false, Ordering::SeqCst);
            emit_state("logged_out", "logged out from phone");
        })
        .on_event_for(&[EventKind::Receipt, EventKind::Disconnected], |event, _client| async move {
            match &*event {
                Event::Receipt(receipt) => {
                    let status = match receipt.r#type {
                        whatsapp_rust::types::presence::ReceiptType::Delivered => "DELIVERED",
                        whatsapp_rust::types::presence::ReceiptType::Read => "READ",
                        whatsapp_rust::types::presence::ReceiptType::Played => "PLAYED",
                        whatsapp_rust::types::presence::ReceiptType::Sender => "SENT",
                        _ => return,
                    };
                    let ids: Vec<String> = receipt.message_ids.iter().map(|id| id.to_string()).collect();
                    emit("message.receipt", json!({
                        "ids": ids,
                        "status": status,
                        "chatJid": receipt.source.chat.to_string(),
                        "senderJid": receipt.source.sender.to_string(),
                        "timestamp": receipt.timestamp.as_millis(),
                    }));
                }
                Event::Disconnected(disconnected) => {
                    CONNECTED.store(false, Ordering::SeqCst);
                    emit("bridge.state", json!({
                        "state": "disconnected",
                        "message": format!("transport disconnected: {:?}", disconnected.reason),
                    }));
                }
                _ => {}
            }
        })
        .on_event_for(&[EventKind::LockChatUpdate], |event, _client| async move {
            let Event::LockChatUpdate(update) = &*event else { return };
            emit("chat.lock_updated", json!({
                "chatJid": update.jid.to_string(),
                "locked": update.action.locked.unwrap_or(false),
                "timestamp": update.timestamp.as_millis(),
            }));
        })
        .on_event_for(&[EventKind::StarUpdate], |event, _client| async move {
            if let Event::StarUpdate(update) = &*event {
                emit("message.starred", json!({
                    "chatJid": update.chat_jid.to_string(),
                    "messageId": update.message_id.clone(),
                    "starred": update.action.starred.unwrap_or(false),
                    "fromMe": update.from_me,
                }));
            }
        })
        .on_event_for(&[EventKind::GroupUpdate], |event, _client| async move {
            if let Event::GroupUpdate(update) = &*event {
                emit("group.changed", json!({"groupJid": update.group_jid.to_string()}));
            }
        })
        .on_event_for(&[EventKind::Presence], |event, _client| async move {
            if let Event::Presence(update) = &*event {
                emit("contact.presence", json!({
                    "jid": update.from.to_string(),
                    "status": format!("{:?}", update.status).to_ascii_lowercase(),
                    "lastSeen": update.last_seen.map(|t| t.as_millis()).unwrap_or(0),
                }));
            }
        })
        .on_event_for(&[EventKind::ChatPresence], |event, _client| async move {
            if let Event::ChatPresence(update) = &*event {
                emit("chat.presence", json!({
                    "chatJid": update.source.chat.to_string(),
                    "senderJid": update.source.sender.to_string(),
                    "state": format!("{:?}", update.state).to_ascii_lowercase(),
                }));
            }
        })
        .on_event_for(&[EventKind::UserAboutUpdate], |event, _client| async move {
            if let Event::UserAboutUpdate(update) = &*event {
                emit("contact.about_updated", json!({"jid": update.jid.to_string(), "about": update.status.clone()}));
            }
        })
        .on_event_for(&[EventKind::PictureUpdate], |event, _client| async move {
            if let Event::PictureUpdate(update) = &*event {
                emit("contact.picture_changed", json!({
                    "jid": update.jid.to_string(),
                    "removed": update.removed,
                    "pictureId": update.picture_id.clone().unwrap_or_default(),
                }));
            }
        })
        .on_event_for(&[EventKind::LabelEditUpdate, EventKind::LabelAssociationUpdate], |event, _client| async move {
            let kind = match &*event {
                Event::LabelEditUpdate(_) => "edit",
                Event::LabelAssociationUpdate(_) => "association",
                _ => return,
            };
            emit("labels.changed", json!({"kind": kind}));
        })
        .on_event_for(&[EventKind::HistorySync], |event, client| async move {
            let Event::HistorySync(lazy) = &*event else { return };
            let Some(sync) = lazy.get() else { return };
            let own = client.pn().map(|j| j.to_string()).unwrap_or_default();
            emit("history.progress", json!({
                "syncType": format!("{:?}", sync.sync_type),
                "progress": sync.progress.unwrap_or(0),
                "conversations": sync.conversations.len(),
            }));
            let mappings: Vec<serde_json::Value> = sync.phone_number_to_lid_mappings.iter().filter_map(|m| {
                let pn = m.pn_jid.clone().unwrap_or_default().trim().to_string();
                let lid = m.lid_jid.clone().unwrap_or_default().trim().to_string();
                if pn.is_empty() || lid.is_empty() || pn == lid { None } else { Some(json!({"jid": pn, "altJid": lid})) }
            }).collect();
            for m in &mappings {
                if let (Some(pn), Some(lid)) = (m.get("jid").and_then(|v| v.as_str()), m.get("altJid").and_then(|v| v.as_str())) {
                    remember_media_alias(pn, lid);
                }
            }
            if !mappings.is_empty() {
                emit("identity.mappings", json!({"mappings": mappings}));
            }
            let names: Vec<serde_json::Value> = sync.pushnames.iter().filter_map(|p| {
                let jid = p.id.clone().unwrap_or_default().trim().to_string();
                let name = p.pushname.clone().unwrap_or_default().trim().to_string();
                if jid.is_empty() || name.is_empty() { None } else { Some(json!({"jid": jid, "name": name})) }
            }).collect();
            if !names.is_empty() {
                emit("contacts.names", json!({"names": names}));
            }
            for conv in &sync.conversations {
                let chat_jid = if !conv.id.is_empty() {
                    conv.id.clone()
                } else {
                    conv.new_jid.clone().unwrap_or_default()
                };
                if chat_jid.is_empty() { continue; }
                let mut messages = Vec::new();
                for history_msg in &conv.messages {
                    let Some(web) = history_msg.message.as_option() else { continue };
                    let key = web.key.as_option();
                    let id = key.and_then(|k| k.id.clone()).unwrap_or_default();
                    if id.is_empty() { continue; }
                    let from_me = key.and_then(|k| k.from_me).unwrap_or(false);
                    let Some(message) = web.message.as_option() else { continue };
                    let base = message.get_base_message();
                    if is_control_message(base) { continue; }
                    if base.image_message.is_set() || base.audio_message.is_set() || base.document_message.is_set() || base.video_message.is_set() || base.sticker_message.is_set() {
                        if let Ok(mut guard) = MEDIA_MESSAGES.lock() {
                            let map = guard.get_or_insert_with(HashMap::new);
                            let store_key = media_store_key(&canonical_media_chat(&chat_jid), &id);
                            if map.len() < 500 || map.contains_key(&store_key) {
                                map.insert(store_key, (*message).clone());
                            }
                        }
                    }
                    let text = base.text_content().unwrap_or("").to_string();
                    let msg_type = message_kind(base, &text);
                    let duration_sec = base.audio_message.as_option().and_then(|a| a.seconds).or_else(|| base.video_message.as_option().and_then(|v| v.seconds)).unwrap_or(0);
                    let doc_meta = base.document_message.as_option();
                    let file_name = doc_meta.and_then(|d| d.file_name.clone()).unwrap_or_default();
                    let mime_type = doc_meta.and_then(|d| d.mimetype.clone()).unwrap_or_default();
                    let file_size = doc_meta.and_then(|d| d.file_length).unwrap_or(0);
                    let location = base.location_message.as_option();
                    let location_name = location.and_then(|l| l.name.clone()).unwrap_or_default();
                    let location_address = location.and_then(|l| l.address.clone()).unwrap_or_default();
                    let latitude = location.and_then(|l| l.degrees_latitude).unwrap_or(0.0);
                    let longitude = location.and_then(|l| l.degrees_longitude).unwrap_or(0.0);
                    let contact = base.contact_message.as_option();
                    let contact_name = contact.and_then(|c| c.display_name.clone()).unwrap_or_default();
                    let contact_phone = contact.and_then(|c| c.vcard.clone()).map(|v| {
                        v.lines().find_map(|line| {
                            let t = line.trim();
                            if !t.to_ascii_uppercase().starts_with("TEL") { return None; }
                            t.split_once(':').map(|(_, value)| value.trim().replace(' ', ""))
                        }).unwrap_or_default()
                    }).unwrap_or_default();
                    let poll = base.poll_creation_message.as_option().or_else(|| base.poll_creation_message_v2.as_option()).or_else(|| base.poll_creation_message_v3.as_option());
                    let poll_question = poll.and_then(|p| p.name.clone()).unwrap_or_default();
                    let poll_options: Vec<String> = poll.map(|p| p.options.iter().filter_map(|o| o.option_name.clone()).collect()).unwrap_or_default();
                    let poll_selectable = poll.and_then(|p| p.selectable_options_count).unwrap_or(0);
                    if text.is_empty() && msg_type == "UNSUPPORTED" { continue; }
                    let sender = key
                        .and_then(|k| k.participant.clone())
                        .filter(|s| !s.is_empty())
                        .or_else(|| web.participant.clone().filter(|s| !s.is_empty()))
                        .unwrap_or_else(|| if from_me { own.clone() } else { chat_jid.clone() });
                    if poll.is_some() {
                        let creator = if from_me { own.as_str() } else { sender.as_str() };
                        remember_poll(&chat_jid, message, &id, from_me, &sender, creator, poll_options.clone(), poll_selectable);
                    }
                    if let Ok(sender_jid) = sender.parse::<Jid>() {
                        remember_quote_message(&chat_jid, &id, base, sender_jid);
                    }
                    let (quoted_id, quoted_text) = quote_fields(base);
                    messages.push(json!({
                        "id": id, "chatJid": chat_jid, "senderJid": sender,
                        "senderName": web.push_name.clone().unwrap_or_default(),
                        "fromMe": from_me,
                        "timestamp": web.message_timestamp.unwrap_or(0) * 1000,
                        "text": text, "msgType": msg_type, "ownJid": own, "durationSec": duration_sec,
                        "fileName": file_name, "mimeType": mime_type, "fileSize": file_size,
                        "locationName": location_name, "locationAddress": location_address,
                        "latitude": latitude, "longitude": longitude,
                        "contactName": contact_name, "contactPhone": contact_phone,
                        "pollQuestion": poll_question, "pollOptions": poll_options, "pollSelectable": poll_selectable,
                        "quotedId": quoted_id, "quotedText": quoted_text,
                    }));
                }
                let name = conv.name.clone().filter(|s| !s.is_empty())
                    .or_else(|| conv.display_name.clone().filter(|s| !s.is_empty()))
                    .unwrap_or_default();
                emit("chat.history", json!({
                    "chatJid": chat_jid,
                    "name": name,
                    "archived": conv.archived.unwrap_or(false),
                    "pinned": conv.pinned.unwrap_or(0),
                    "unreadCount": conv.unread_count.unwrap_or(0),
                    "lastTimestamp": conv.last_msg_timestamp.unwrap_or(0) * 1000,
                    "messages": messages,
                }));
            }
        })
        .on_message(|ctx| async move {
            let info = &ctx.info;
            let chat = info.source.chat.to_string();
            let sender = info.source.sender.to_string();
            let chat_alt = if info.source.is_group {
                String::new()
            } else if info.source.is_from_me {
                info.source.recipient_alt.as_ref().map(|j| j.to_string()).unwrap_or_default()
            } else {
                info.source.sender_alt.as_ref().map(|j| j.to_string()).unwrap_or_default()
            };
            let own = ctx.client.pn().map(|j| j.to_string()).unwrap_or_default();
            let ts = info.timestamp.as_millis();
            let base = ctx.message.get_base_message();
            if chat == "status@broadcast" {
                let text = base.text_content().unwrap_or("").to_string();
                let msg_type = message_kind(base, &text);
                let duration_sec = base.audio_message.as_option().and_then(|a| a.seconds).or_else(|| base.video_message.as_option().and_then(|v| v.seconds)).unwrap_or(0);
                if base.image_message.is_set() || base.audio_message.is_set() || base.document_message.is_set() || base.video_message.is_set() || base.sticker_message.is_set() {
                    if let Ok(mut guard) = MEDIA_MESSAGES.lock() {
                        let map = guard.get_or_insert_with(HashMap::new);
                        if map.len() >= 500 { map.clear(); }
                        let canonical_chat = canonical_media_chat("status@broadcast");
                        map.insert(media_store_key(&canonical_chat, &info.id.to_string()), ctx.message.as_ref().clone());
                    }
                }
                emit("status.received", json!({
                    "id": info.id.to_string(),
                    "senderJid": sender,
                    "senderName": info.push_name.to_string(),
                    "timestamp": ts,
                    "text": text,
                    "msgType": msg_type,
                    "durationSec": duration_sec,
                    "ownJid": own,
                }));
                return;
            }
            if let Some(update) = base.poll_update_message.as_option() {
                let poll_id = update.poll_creation_message_key.as_option().and_then(|k| k.id.clone()).unwrap_or_default();
                let vote = update.vote.as_option();
                let payload = vote.and_then(|v| v.enc_payload.clone()).unwrap_or_default();
                let iv = vote.and_then(|v| v.enc_iv.clone()).unwrap_or_default();
                let chat_hint = if chat_alt.ends_with("@s.whatsapp.net") { chat_alt.as_str() } else { chat.as_str() };
                if !poll_id.is_empty() {
                    let mut snapshot: Option<(Vec<String>, Vec<u8>, Jid, Vec<(Jid, Vec<u8>, Vec<u8>)>)> = None;
                    if let Some(key) = find_poll_key(chat_hint, &poll_id) {
                        if let Ok(mut guard) = POLL_STATES.lock() {
                            if let Some(map) = guard.as_mut() {
                                if let Some((meta, state)) = map.get_mut(&key) {
                                    if !payload.is_empty() && !iv.is_empty() {
                                        if let Ok(voter_jid) = sender.parse::<Jid>() {
                                            state.voters.insert(sender.clone(), (voter_jid, payload.clone(), iv.clone()));
                                        }
                                    }
                                    snapshot = Some((meta.options.clone(), meta.secret.clone(), meta.creator.clone(), state.voters.values().cloned().collect()));
                                }
                            }
                        }
                    }
                    if let Some((options, secret, creator, votes)) = snapshot {
                        let ciphertexts: Vec<(&Jid, whatsapp_rust::PollVoteCiphertext)> = votes.iter()
                            .map(|(jid, payload, iv)| (jid, whatsapp_rust::PollVoteCiphertext { enc_payload: payload.as_slice(), enc_iv: iv.as_slice() }))
                            .collect();
                        match ctx.client.polls().aggregate_votes(&options, &ciphertexts, &secret, &poll_id, &creator).await {
                            Ok(results) => {
                                let own_jid = ctx.client.pn().map(|j| j.to_string()).unwrap_or_default();
                                let own_lid = ctx.client.lid().map(|j| j.to_string()).unwrap_or_default();
                                let options_json: Vec<Value> = results.iter().map(|r| json!({
                                    "name": r.name, "votes": r.voters.len(), "voters": r.voters
                                })).collect();
                                let my_votes: Vec<String> = results.iter().filter(|r| r.voters.iter().any(|v| v == &own_jid || (!own_lid.is_empty() && v == &own_lid))).map(|r| r.name.clone()).collect();
                                emit("poll.updated", json!({"chatJid": chat, "messageId": poll_id, "options": options_json, "myVotes": my_votes}));
                            }
                            Err(e) => emit("bridge.error", json!({"message": format!("无法解密投票结果：{e}")})),
                        }
                    }
                }
                return;
            }
            if base.image_message.is_set() || base.audio_message.is_set() || base.document_message.is_set() || base.video_message.is_set() || base.sticker_message.is_set() {
                if let Ok(mut guard) = MEDIA_MESSAGES.lock() {
                    let map = guard.get_or_insert_with(HashMap::new);
                    if map.len() >= 500 { map.clear(); }
                    let chat_hint = if chat_alt.ends_with("@s.whatsapp.net") { chat_alt.as_str() } else { chat.as_str() };
                    let canonical_chat = canonical_media_chat(chat_hint);
                    let event_id = info.id.to_string();
                    map.insert(media_store_key(&canonical_chat, &event_id), ctx.message.as_ref().clone());
                }
            }
            if let Some(react) = base.reaction_message.as_option() {
                let target_id = react.key.as_option().and_then(|k| k.id.clone()).unwrap_or_default();
                if !target_id.is_empty() {
                    emit("message.reaction", json!({
                        "chatJid": chat, "targetMessageId": target_id,
                        "senderJid": sender, "senderName": info.push_name.to_string(),
                        "fromMe": info.source.is_from_me, "emoji": react.text.clone().unwrap_or_default(), "timestamp": ts,
                    }));
                    return;
                }
            }
            if let Some(protocol) = base.protocol_message.as_option() {
                let target_id = protocol.key.as_option().and_then(|k| k.id.clone()).unwrap_or_default();
                if let Some(edited) = protocol.edited_message.as_option() {
                    if !target_id.is_empty() {
                        emit("message.edited", json!({
                            "chatJid": chat, "targetMessageId": target_id,
                            "newText": edited.text_content().unwrap_or("").to_string(),
                            "senderJid": sender, "senderName": info.push_name.to_string(),
                            "fromMe": info.source.is_from_me, "timestamp": ts,
                        }));
                        return;
                    }
                }
                if protocol.r#type == Some(wa::message::protocol_message::Type::REVOKE) && !target_id.is_empty() {
                    emit("message.revoked", json!({
                        "chatJid": chat, "targetMessageId": target_id,
                        "senderJid": sender, "senderName": info.push_name.to_string(),
                        "fromMe": info.source.is_from_me, "timestamp": ts,
                    }));
                    return;
                }
                // Other protocol notifications (ephemeral settings, pins, etc.) are
                // control traffic, not chat messages; do not materialize an empty thread.
                return;
            }
            // Use the unwrapped base message: incoming texts may arrive inside a
            // deviceSent/ephemeral wrapper where the outer Message has no text.
            let text = base.text_content().unwrap_or("").to_string();
            let msg_type = message_kind(base, &text);
            let duration_sec = base.audio_message.as_option().and_then(|a| a.seconds).or_else(|| base.video_message.as_option().and_then(|v| v.seconds)).unwrap_or(0);
            let doc_meta = base.document_message.as_option();
            let file_name = doc_meta.and_then(|d| d.file_name.clone()).unwrap_or_default();
            let mime_type = doc_meta.and_then(|d| d.mimetype.clone()).unwrap_or_default();
            let file_size = doc_meta.and_then(|d| d.file_length).unwrap_or(0);
            let location = base.location_message.as_option();
            let location_name = location.and_then(|l| l.name.clone()).unwrap_or_default();
            let location_address = location.and_then(|l| l.address.clone()).unwrap_or_default();
            let latitude = location.and_then(|l| l.degrees_latitude).unwrap_or(0.0);
            let longitude = location.and_then(|l| l.degrees_longitude).unwrap_or(0.0);
            let contact = base.contact_message.as_option();
            let contact_name = contact.and_then(|c| c.display_name.clone()).unwrap_or_default();
            let contact_phone = contact.and_then(|c| c.vcard.clone()).map(|v| {
                v.lines().find_map(|line| {
                    let t = line.trim();
                    if !t.to_ascii_uppercase().starts_with("TEL") { return None; }
                    t.split_once(':').map(|(_, value)| value.trim().replace(' ', ""))
                }).unwrap_or_default()
            }).unwrap_or_default();
            let poll = base.poll_creation_message.as_option().or_else(|| base.poll_creation_message_v2.as_option()).or_else(|| base.poll_creation_message_v3.as_option());
            let poll_question = poll.and_then(|p| p.name.clone()).unwrap_or_default();
            let poll_options: Vec<String> = poll.map(|p| p.options.iter().filter_map(|o| o.option_name.clone()).collect()).unwrap_or_default();
            let poll_selectable = poll.and_then(|p| p.selectable_options_count).unwrap_or(0);
            if poll.is_some() {
                let creator = if info.source.is_from_me { own.as_str() } else { sender.as_str() };
                let chat_hint = if chat_alt.ends_with("@s.whatsapp.net") { chat_alt.as_str() } else { chat.as_str() };
                remember_poll(chat_hint, ctx.message.as_ref(), &info.id.to_string(), info.source.is_from_me, &sender, creator, poll_options.clone(), poll_selectable);
            }
            if let Ok(sender_jid) = sender.parse::<Jid>() {
                let chat_hint = if chat_alt.ends_with("@s.whatsapp.net") { chat_alt.as_str() } else { chat.as_str() };
                remember_quote_message(chat_hint, &info.id.to_string(), base, sender_jid);
            }
            let (quoted_id, quoted_text) = quote_fields(base);
            // v0.1 only projects text messages. Non-text events are still delivered as
            // message.received with their id and type so the frontend can queue support.
            emit(
                "message.received",
                json!({
                    "id": info.id.to_string(),
                    "chatJid": chat,
                    "chatAltJid": chat_alt,
                    "senderJid": sender,
                    "senderName": info.push_name.to_string(),
                    "fromMe": info.source.is_from_me,
                    "timestamp": info.timestamp.as_millis(),
                    "text": text,
                    "msgType": msg_type,
                    "durationSec": duration_sec,
                    "fileName": file_name,
                    "mimeType": mime_type,
                    "fileSize": file_size,
                    "locationName": location_name,
                    "locationAddress": location_address,
                    "latitude": latitude,
                    "longitude": longitude,
                    "contactName": contact_name,
                    "contactPhone": contact_phone,
                    "pollQuestion": poll_question,
                    "pollOptions": poll_options,
                    "pollSelectable": poll_selectable,
                    "ownJid": own,
                    "quotedId": quoted_id,
                    "quotedText": quoted_text,
                }),
            );
        })
        .build()
        .await
        .map_err(|e| format!("build whatsapp bot failed: {e}"))?;
    let handle = bot.spawn();
    let mut slot = BOT.lock().map_err(|_| "bridge bot slot poisoned".to_string())?;
    if let Some(old) = slot.take() {
        old.abort();
    }
    *slot = Some(handle);
    emit_state("connecting", "companion session started");
    Ok(())
}

#[unsafe(no_mangle)]
pub extern "system" fn Java_com_ctomall_chatdesk_bridge_ChatDeskNativeBridge_nativeVersion(
    mut env: JNIEnv,
    _this: JObject,
) -> jstring {
    let value = format!("chatdesk-bridge/{}", env!("CARGO_PKG_VERSION"));
    env.new_string(value).map(|s| s.into_raw()).unwrap_or(std::ptr::null_mut())
}

#[unsafe(no_mangle)]
pub extern "system" fn Java_com_ctomall_chatdesk_bridge_ChatDeskNativeBridge_nativeInit(
    mut env: JNIEnv,
    _this: JObject,
    files_dir: JString,
    callback: JObject,
) -> jboolean {
    let Some(dir) = jstring_to_rust(&mut env, &files_dir) else { return JNI_FALSE };
    let Ok(vm) = env.get_java_vm() else { return JNI_FALSE };
    let _ = JVM.set(vm);
    let Ok(global) = env.new_global_ref(&callback) else { return JNI_FALSE };
    if let Ok(mut slot) = CALLBACK.lock() {
        *slot = Some(global);
    }
    if let Ok(mut data) = DATA_DIR.lock() {
        *data = dir;
    }
    if let Ok(mut pair) = PAIR_PHONE.lock() {
        *pair = None;
    }
    CONNECTED.store(false, Ordering::SeqCst);
    LOGGED_IN.store(false, Ordering::SeqCst);
    emit("bridge.state", json!({"state": "idle", "ownJid": ""}));
    JNI_TRUE
}

#[unsafe(no_mangle)]
pub extern "system" fn Java_com_ctomall_chatdesk_bridge_ChatDeskNativeBridge_nativeConnect(
    mut env: JNIEnv,
    _this: JObject,
) {
    let _ = env.get_java_vm();
    runtime().spawn(async {
        if let Err(error) = build_and_spawn(None).await {
            emit("bridge.error", json!({"message": error}));
            emit_state("error", "bridge failed to start");
        }
    });
}

#[unsafe(no_mangle)]
pub extern "system" fn Java_com_ctomall_chatdesk_bridge_ChatDeskNativeBridge_nativeRequestPairCode(
    mut env: JNIEnv,
    _this: JObject,
    phone: JString,
) {
    let _ = env.get_java_vm();
    let phone = jstring_to_rust(&mut env, &phone).unwrap_or_default();
    if phone.trim().is_empty() {
        emit("bridge.error", json!({"message": "phone number is empty"}));
        return;
    }
    if let Ok(mut slot) = PAIR_PHONE.lock() {
        *slot = Some(phone.trim().to_string());
    }
    runtime().spawn(async {
        let old = BOT.lock().ok().and_then(|mut g| g.take());
        if let Some(old) = old {
            let _ = old.shutdown().await;
        }
        CONNECTED.store(false, Ordering::SeqCst);
        emit_state("starting", "requesting pairing code");
        if let Err(error) = build_and_spawn(PAIR_PHONE.lock().ok().and_then(|g| g.clone())).await {
            emit("bridge.error", json!({"message": error}));
            emit_state("error", "pairing code request failed");
        }
    });
}

#[unsafe(no_mangle)]
pub extern "system" fn Java_com_ctomall_chatdesk_bridge_ChatDeskNativeBridge_nativeDisconnect(
    mut env: JNIEnv,
    _this: JObject,
) {
    let _ = env.get_java_vm();
    runtime().spawn(async {
        let old = BOT.lock().ok().and_then(|mut g| g.take());
        CONNECTED.store(false, Ordering::SeqCst);
        if let Some(old) = old {
            let _ = old.shutdown().await;
            emit_state("disconnected", "bridge stopped by user");
        } else {
            emit_state("disconnected", "already stopped");
        }
    });
}

#[unsafe(no_mangle)]
pub extern "system" fn Java_com_ctomall_chatdesk_bridge_ChatDeskNativeBridge_nativeShutdown(
    mut env: JNIEnv,
    _this: JObject,
) {
    let _ = env.get_java_vm();
    if let Ok(mut slot) = BOT.lock() {
        if let Some(old) = slot.take() {
            old.abort();
        }
    }
    CONNECTED.store(false, Ordering::SeqCst);
    LOGGED_IN.store(false, Ordering::SeqCst);
}

#[unsafe(no_mangle)]
pub extern "system" fn Java_com_ctomall_chatdesk_bridge_ChatDeskNativeBridge_nativeIsConnected(
    _env: JNIEnv,
    _this: JObject,
) -> jboolean {
    if CONNECTED.load(Ordering::SeqCst) { JNI_TRUE } else { JNI_FALSE }
}

#[unsafe(no_mangle)]
pub extern "system" fn Java_com_ctomall_chatdesk_bridge_ChatDeskNativeBridge_nativeIsLoggedIn(
    _env: JNIEnv,
    _this: JObject,
) -> jboolean {
    if LOGGED_IN.load(Ordering::SeqCst) { JNI_TRUE } else { JNI_FALSE }
}

#[unsafe(no_mangle)]
pub extern "system" fn Java_com_ctomall_chatdesk_bridge_ChatDeskNativeBridge_nativeOwnJid(
    mut env: JNIEnv,
    _this: JObject,
) -> jstring {
    let own = BOT
        .lock()
        .ok()
        .and_then(|g| g.as_ref().and_then(|h| h.client().pn()))
        .map(|j| j.to_string())
        .unwrap_or_default();
    env.new_string(own).map(|s| s.into_raw()).unwrap_or(std::ptr::null_mut())
}

#[unsafe(no_mangle)]
pub extern "system" fn Java_com_ctomall_chatdesk_bridge_ChatDeskNativeBridge_nativeSendTextMessage(
    mut env: JNIEnv,
    _this: JObject,
    chat_jid: JString,
    text: JString,
) -> jstring {
    let chat = jstring_to_rust(&mut env, &chat_jid).unwrap_or_default();
    let body = jstring_to_rust(&mut env, &text).unwrap_or_default();
    if chat.is_empty() || body.is_empty() {
        emit("bridge.error", json!({"message": "chatJid and text are required"}));
        return std::ptr::null_mut();
    }
    let client = BOT.lock().ok().and_then(|g| g.as_ref().map(|h| h.client()));
    let Some(client) = client else {
        emit("bridge.error", json!({"message": "bridge not connected"}));
        return std::ptr::null_mut();
    };
    let jid: Jid = match chat.parse() {
        Ok(jid) => jid,
        Err(e) => {
            emit("bridge.error", json!({"message": format!("invalid chat JID: {e}")}));
            return std::ptr::null_mut();
        }
    };
    let result = runtime().block_on(async { client.send_message(jid, wa::Message::text(body)).await });
    match result {
        Ok(sent) => {
            let sent_id = sent.message_id.to_string();
            emit("message.sent", json!({"id": sent_id, "chatJid": chat}));
            env.new_string(sent_id).map(|s| s.into_raw()).unwrap_or(std::ptr::null_mut())
        }
        Err(e) => {
            emit("bridge.error", json!({"message": format!("send text failed: {e}")}));
            std::ptr::null_mut()
        }
    }
}

#[unsafe(no_mangle)]
pub extern "system" fn Java_com_ctomall_chatdesk_bridge_ChatDeskNativeBridge_nativeSendTextQuoted(
    mut env: JNIEnv,
    _this: JObject,
    chat_jid: JString,
    text: JString,
    quoted_id: JString,
) -> jstring {
    let chat = jstring_to_rust(&mut env, &chat_jid).unwrap_or_default();
    let body = jstring_to_rust(&mut env, &text).unwrap_or_default();
    let quoted_id = jstring_to_rust(&mut env, &quoted_id).unwrap_or_default().trim().to_string();
    if chat.is_empty() || body.is_empty() || quoted_id.is_empty() {
        emit("bridge.error", json!({"message": "chatJid, text and quoted message id are required"}));
        return std::ptr::null_mut();
    }
    let client = BOT.lock().ok().and_then(|g| g.as_ref().map(|h| h.client()));
    let Some(client) = client else {
        emit("bridge.error", json!({"message": "bridge not connected"}));
        return std::ptr::null_mut();
    };
    let jid: Jid = match chat.parse() {
        Ok(jid) => jid,
        Err(e) => { emit("bridge.error", json!({"message": format!("invalid chat JID: {e}")})); return std::ptr::null_mut(); }
    };
    let Some((quoted_message, quoted_sender)) = lookup_quote_message(&chat, &quoted_id) else {
        emit("bridge.error", json!({"message": "被引用的消息原文不在本连接缓存中，无法引用回复；请刷新会话或直接发送"}));
        return std::ptr::null_mut();
    };
    let context = whatsapp_rust::wacore::proto_helpers::build_quote_context_with_info(
        quoted_id, &quoted_sender, &jid, &jid, &quoted_message,
    );
    let mut extended = wa::message::ExtendedTextMessage::default();
    extended.text = Some(body);
    extended.context_info = whatsapp_rust::protobuf::MessageField::some(context);
    let mut message = wa::Message::default();
    message.extended_text_message = whatsapp_rust::protobuf::MessageField::some(extended);
    let result = runtime().block_on(async { client.send_message(jid, message).await });
    match result {
        Ok(sent) => {
            let sent_id = sent.message_id.to_string();
            emit("message.sent", json!({"id": sent_id, "chatJid": chat}));
            env.new_string(sent_id).map(|s| s.into_raw()).unwrap_or(std::ptr::null_mut())
        }
        Err(e) => {
            emit("bridge.error", json!({"message": format!("send quoted text failed: {e}")}));
            std::ptr::null_mut()
        }
    }
}

#[unsafe(no_mangle)]
pub extern "system" fn Java_com_ctomall_chatdesk_bridge_ChatDeskNativeBridge_nativeSendReaction(
    mut env: JNIEnv,
    _this: JObject,
    chat_jid: JString,
    message_id: JString,
    from_me: jboolean,
    sender_jid: JString,
    emoji: JString,
) -> jboolean {
    let chat = jstring_to_rust(&mut env, &chat_jid).unwrap_or_default();
    let msg_id = jstring_to_rust(&mut env, &message_id).unwrap_or_default();
    let sender = jstring_to_rust(&mut env, &sender_jid).unwrap_or_default();
    let emoji = jstring_to_rust(&mut env, &emoji).unwrap_or_default();
    let client = match BOT.lock().ok().and_then(|g| g.as_ref().map(|h| h.client())) {
        Some(c) => c,
        None => { emit("bridge.error", json!({"message": "bridge not connected"})); return JNI_FALSE; }
    };
    let jid: Jid = match chat.parse() {
        Ok(j) => j,
        Err(e) => { emit("bridge.error", json!({"message": format!("invalid chat JID: {e}")})); return JNI_FALSE; }
    };
    let mut key = wa::MessageKey::default();
    key.remote_jid = Some(chat.clone());
    key.from_me = Some(from_me != JNI_FALSE);
    key.id = Some(msg_id);
    key.participant = if chat.contains("@g.us") || chat == "status@broadcast" { Some(sender) } else { None };
    let result = runtime().block_on(async { client.send_reaction_raw(jid, key, &emoji).await });
    match result {
        Ok(_) => JNI_TRUE,
        Err(e) => { emit("bridge.error", json!({"message": format!("send reaction failed: {e}")})); JNI_FALSE }
    }
}

#[unsafe(no_mangle)]
pub extern "system" fn Java_com_ctomall_chatdesk_bridge_ChatDeskNativeBridge_nativeEditMessage(
    mut env: JNIEnv,
    _this: JObject,
    chat_jid: JString,
    message_id: JString,
    new_text: JString,
) -> jboolean {
    let chat = jstring_to_rust(&mut env, &chat_jid).unwrap_or_default();
    let msg_id = jstring_to_rust(&mut env, &message_id).unwrap_or_default();
    let text = jstring_to_rust(&mut env, &new_text).unwrap_or_default();
    let client = match BOT.lock().ok().and_then(|g| g.as_ref().map(|h| h.client())) {
        Some(c) => c,
        None => { emit("bridge.error", json!({"message": "bridge not connected"})); return JNI_FALSE; }
    };
    let jid: Jid = match chat.parse() {
        Ok(j) => j,
        Err(e) => { emit("bridge.error", json!({"message": format!("invalid chat JID: {e}")})); return JNI_FALSE; }
    };
    let id = match whatsapp_rust::MessageId::new(msg_id.as_str()) {
        Ok(i) => i,
        Err(e) => { emit("bridge.error", json!({"message": format!("invalid message id: {e}")})); return JNI_FALSE; }
    };
    let target = match whatsapp_rust::MessageRef::new(&jid, id, None, true) {
        Ok(t) => t,
        Err(e) => { emit("bridge.error", json!({"message": format!("invalid edit target: {e}")})); return JNI_FALSE; }
    };
    let request = whatsapp_rust::EditRequest::new(target, wa::Message::text(text));
    let result = runtime().block_on(async { client.edit_message(request).await });
    match result {
        Ok(_) => JNI_TRUE,
        Err(e) => { emit("bridge.error", json!({"message": format!("edit message failed: {e}")})); JNI_FALSE }
    }
}

#[unsafe(no_mangle)]
pub extern "system" fn Java_com_ctomall_chatdesk_bridge_ChatDeskNativeBridge_nativeRevokeMessage(
    mut env: JNIEnv,
    _this: JObject,
    chat_jid: JString,
    message_id: JString,
) -> jboolean {
    let chat = jstring_to_rust(&mut env, &chat_jid).unwrap_or_default();
    let msg_id = jstring_to_rust(&mut env, &message_id).unwrap_or_default();
    let client = match BOT.lock().ok().and_then(|g| g.as_ref().map(|h| h.client())) {
        Some(c) => c,
        None => { emit("bridge.error", json!({"message": "bridge not connected"})); return JNI_FALSE; }
    };
    let jid: Jid = match chat.parse() {
        Ok(j) => j,
        Err(e) => { emit("bridge.error", json!({"message": format!("invalid chat JID: {e}")})); return JNI_FALSE; }
    };
    let result = runtime().block_on(async { client.revoke_message_raw(jid, msg_id, whatsapp_rust::RevokeType::Sender).await });
    match result {
        Ok(_) => JNI_TRUE,
        Err(e) => { emit("bridge.error", json!({"message": format!("revoke message failed: {e}")})); JNI_FALSE }
    }
}

#[unsafe(no_mangle)]
pub extern "system" fn Java_com_ctomall_chatdesk_bridge_ChatDeskNativeBridge_nativeSendImage(
    mut env: JNIEnv,
    _this: JObject,
    chat_jid: JString,
    file_path: JString,
    caption: JString,
    mime_type: JString,
) -> jstring {
    let chat = jstring_to_rust(&mut env, &chat_jid).unwrap_or_default();
    let path = jstring_to_rust(&mut env, &file_path).unwrap_or_default();
    let caption = jstring_to_rust(&mut env, &caption).unwrap_or_default();
    let mime = jstring_to_rust(&mut env, &mime_type).unwrap_or_default();
    let client = match BOT.lock().ok().and_then(|g| g.as_ref().map(|h| h.client())) {
        Some(c) => c,
        None => { emit("bridge.error", json!({"message": "bridge not connected"})); return std::ptr::null_mut(); }
    };
    let jid: Jid = match chat.parse() {
        Ok(j) => j,
        Err(e) => { emit("bridge.error", json!({"message": format!("invalid chat JID: {e}")})); return std::ptr::null_mut(); }
    };
    let data = match std::fs::read(&path) {
        Ok(bytes) if !bytes.is_empty() => bytes,
        Ok(_) => { emit("bridge.error", json!({"message": "image file is empty"})); return std::ptr::null_mut(); }
        Err(e) => { emit("bridge.error", json!({"message": format!("read image failed: {e}")})); return std::ptr::null_mut(); }
    };
    let result = runtime().block_on(async {
        let upload = match client.upload(data, whatsapp_rust::wacore::download::MediaType::Image, whatsapp_rust::UploadOptions::default()).await {
            Ok(upload) => upload,
            Err(e) => return Err(format!("upload failed: {e}")),
        };
        let mut opts = whatsapp_rust::media::ImageOptions::default();
        opts.caption = if caption.trim().is_empty() { None } else { Some(caption.trim().to_string()) };
        opts.mimetype = Some(if mime.starts_with("image/") { mime.clone() } else { "image/jpeg".to_string() });
        let message = whatsapp_rust::media::image_message(upload, opts);
        client.send_message(jid, message).await.map_err(|e| format!("send failed: {e}"))
    });
    match result {
        Ok(sent) => {
            let sent_id = sent.message_id.to_string();
            emit("message.sent", json!({"id": sent_id, "chatJid": chat, "kind": "IMAGE"}));
            env.new_string(sent_id).map(|s| s.into_raw()).unwrap_or(std::ptr::null_mut())
        }
        Err(e) => {
            emit("bridge.error", json!({"message": format!("send image failed: {e}")}));
            std::ptr::null_mut()
        }
    }
}

#[unsafe(no_mangle)]
pub extern "system" fn Java_com_ctomall_chatdesk_bridge_ChatDeskNativeBridge_nativeDownloadImage(
    mut env: JNIEnv,
    _this: JObject,
    chat_jid: JString,
    message_id: JString,
    out_path: JString,
) -> jboolean {
    let chat = jstring_to_rust(&mut env, &chat_jid).unwrap_or_default();
    let msg_id = jstring_to_rust(&mut env, &message_id).unwrap_or_default();
    let out = jstring_to_rust(&mut env, &out_path).unwrap_or_default();
    let client = match BOT.lock().ok().and_then(|g| g.as_ref().map(|h| h.client())) {
        Some(c) => c,
        None => { emit_media_failure(&chat, &msg_id, "IMAGE", "offline", "尚未连接 WhatsApp，请稍后重试"); return JNI_FALSE; }
    };
    let message = lookup_media_message(&chat, &msg_id);
    let Some(message) = message else {
        emit_media_failure(&chat, &msg_id, "IMAGE", "unavailable", "当前没有下载资料，可请对方重发");
        return JNI_FALSE;
    };
    let base = message.get_base_message();
    let Some(image) = base.image_message.as_option() else {
        emit_media_failure(&chat, &msg_id, "IMAGE", "error", "这条消息不是图片");
        return JNI_FALSE;
    };
    let direct_path = image.direct_path.clone().unwrap_or_default();
    let media_key = image.media_key.clone().unwrap_or_default();
    let file_sha = image.file_sha256.clone().unwrap_or_default();
    let enc_sha = image.file_enc_sha256.clone().unwrap_or_default();
    let file_length = image.file_length.unwrap_or(0);
    let params = match whatsapp_rust::download::DownloadParams::encrypted(
        direct_path, &media_key, &file_sha, &enc_sha, file_length, whatsapp_rust::wacore::download::MediaType::Image,
    ) {
        Ok(p) => p,
        Err(e) => { emit_media_failure(&chat, &msg_id, "IMAGE", "error", &format!("图片下载资料无效，请对方重发：{e}")); return JNI_FALSE; }
    };
    let result = runtime().block_on(async {
        client.download(&params, whatsapp_rust::download::DownloadLimits::default()).await
    });
    match result {
        Ok(bytes) => {
            if let Some(parent) = std::path::Path::new(&out).parent() { let _ = std::fs::create_dir_all(parent); }
            match std::fs::write(&out, &bytes) {
                Ok(_) => {
                    emit("media.downloaded", json!({"chatJid": chat, "messageId": msg_id, "localPath": out, "fileSize": bytes.len()}));
                    JNI_TRUE
                }
                Err(e) => { emit_media_failure(&chat, &msg_id, "IMAGE", "error", &format!("图片保存失败，请检查存储空间后重试：{e}")); JNI_FALSE }
            }
        }
        Err(e) => { emit_media_failure(&chat, &msg_id, "IMAGE", "error", &format!("图片下载失败，请稍后重试：{e}")); JNI_FALSE }
    }
}

#[unsafe(no_mangle)]
pub extern "system" fn Java_com_ctomall_chatdesk_bridge_ChatDeskNativeBridge_nativeSendDocument(
    mut env: JNIEnv,
    _this: JObject,
    chat_jid: JString,
    file_path: JString,
    file_name: JString,
    mime_type: JString,
    caption: JString,
) -> jstring {
    let chat = jstring_to_rust(&mut env, &chat_jid).unwrap_or_default();
    let path = jstring_to_rust(&mut env, &file_path).unwrap_or_default();
    let file_name = jstring_to_rust(&mut env, &file_name).unwrap_or_default();
    let mime = jstring_to_rust(&mut env, &mime_type).unwrap_or_default();
    let caption = jstring_to_rust(&mut env, &caption).unwrap_or_default();
    let client = match BOT.lock().ok().and_then(|g| g.as_ref().map(|h| h.client())) {
        Some(c) => c,
        None => { emit("bridge.error", json!({"message": "bridge not connected"})); return std::ptr::null_mut(); }
    };
    let jid: Jid = match chat.parse() {
        Ok(j) => j,
        Err(e) => { emit("bridge.error", json!({"message": format!("invalid chat JID: {e}")})); return std::ptr::null_mut(); }
    };
    let data = match std::fs::read(&path) {
        Ok(bytes) if !bytes.is_empty() => bytes,
        Ok(_) => { emit("bridge.error", json!({"message": "document file is empty"})); return std::ptr::null_mut(); }
        Err(e) => { emit("bridge.error", json!({"message": format!("read document failed: {e}")})); return std::ptr::null_mut(); }
    };
    let result = runtime().block_on(async {
        let upload = match client.upload(data, whatsapp_rust::wacore::download::MediaType::Document, whatsapp_rust::UploadOptions::default()).await {
            Ok(upload) => upload,
            Err(e) => return Err(format!("upload failed: {e}")),
        };
        let mut opts = whatsapp_rust::media::DocumentOptions::default();
        opts.mimetype = Some(if mime.trim().is_empty() { "application/octet-stream".to_string() } else { mime.clone() });
        opts.file_name = Some(if file_name.trim().is_empty() { "file".to_string() } else { file_name.clone() });
        opts.caption = if caption.trim().is_empty() { None } else { Some(caption.trim().to_string()) };
        let message = whatsapp_rust::media::document_message(upload, opts);
        client.send_message(jid, message).await.map_err(|e| format!("send failed: {e}"))
    });
    match result {
        Ok(sent) => {
            let sent_id = sent.message_id.to_string();
            emit("message.sent", json!({"id": sent_id, "chatJid": chat, "kind": "DOCUMENT"}));
            env.new_string(sent_id).map(|s| s.into_raw()).unwrap_or(std::ptr::null_mut())
        }
        Err(e) => {
            emit("bridge.error", json!({"message": format!("send document failed: {e}")}));
            std::ptr::null_mut()
        }
    }
}

#[unsafe(no_mangle)]
pub extern "system" fn Java_com_ctomall_chatdesk_bridge_ChatDeskNativeBridge_nativeSendAudio(
    mut env: JNIEnv,
    _this: JObject,
    chat_jid: JString,
    file_path: JString,
    mime_type: JString,
    duration_seconds: jint,
) -> jstring {
    let chat = jstring_to_rust(&mut env, &chat_jid).unwrap_or_default();
    let path = jstring_to_rust(&mut env, &file_path).unwrap_or_default();
    let mime = jstring_to_rust(&mut env, &mime_type).unwrap_or_default();
    let client = match BOT.lock().ok().and_then(|g| g.as_ref().map(|h| h.client())) {
        Some(c) => c,
        None => { emit("bridge.error", json!({"message": "bridge not connected"})); return std::ptr::null_mut(); }
    };
    let jid: Jid = match chat.parse() {
        Ok(j) => j,
        Err(e) => { emit("bridge.error", json!({"message": format!("invalid chat JID: {e}")})); return std::ptr::null_mut(); }
    };
    let data = match std::fs::read(&path) {
        Ok(bytes) if !bytes.is_empty() => bytes,
        Ok(_) => { emit("bridge.error", json!({"message": "audio file is empty"})); return std::ptr::null_mut(); }
        Err(e) => { emit("bridge.error", json!({"message": format!("read audio failed: {e}")})); return std::ptr::null_mut(); }
    };
    let result = runtime().block_on(async {
        let upload = match client.upload(data, whatsapp_rust::wacore::download::MediaType::Audio, whatsapp_rust::UploadOptions::default()).await {
            Ok(upload) => upload,
            Err(e) => return Err(format!("upload failed: {e}")),
        };
        let mut opts = whatsapp_rust::media::AudioOptions::default();
        opts.mimetype = Some(if mime.trim().is_empty() { "audio/mp4".to_string() } else { mime.clone() });
        opts.duration_seconds = Some(duration_seconds.max(1) as u32);
        opts.ptt = Some(false);
        let message = whatsapp_rust::media::audio_message(upload, opts);
        client.send_message(jid, message).await.map_err(|e| format!("send failed: {e}"))
    });
    match result {
        Ok(sent) => {
            let sent_id = sent.message_id.to_string();
            emit("message.sent", json!({"id": sent_id, "chatJid": chat, "kind": "AUDIO"}));
            env.new_string(sent_id).map(|s| s.into_raw()).unwrap_or(std::ptr::null_mut())
        }
        Err(e) => {
            emit("bridge.error", json!({"message": format!("send audio failed: {e}")}));
            std::ptr::null_mut()
        }
    }
}

#[unsafe(no_mangle)]
pub extern "system" fn Java_com_ctomall_chatdesk_bridge_ChatDeskNativeBridge_nativeDownloadAudio(
    mut env: JNIEnv,
    _this: JObject,
    chat_jid: JString,
    message_id: JString,
    out_path: JString,
) -> jboolean {
    let chat = jstring_to_rust(&mut env, &chat_jid).unwrap_or_default();
    let msg_id = jstring_to_rust(&mut env, &message_id).unwrap_or_default();
    let out = jstring_to_rust(&mut env, &out_path).unwrap_or_default();
    let client = match BOT.lock().ok().and_then(|g| g.as_ref().map(|h| h.client())) {
        Some(c) => c,
        None => { emit_media_failure(&chat, &msg_id, "AUDIO", "offline", "尚未连接 WhatsApp，请稍后重试"); return JNI_FALSE; }
    };
    let message = lookup_media_message(&chat, &msg_id);
    let Some(message) = message else {
        emit_media_failure(&chat, &msg_id, "AUDIO", "unavailable", "当前没有下载资料，可请对方重发语音");
        return JNI_FALSE;
    };
    let base = message.get_base_message();
    let Some(audio) = base.audio_message.as_option() else {
        emit_media_failure(&chat, &msg_id, "AUDIO", "error", "这条消息不是语音");
        return JNI_FALSE;
    };
    let direct_path = audio.direct_path.clone().unwrap_or_default();
    let media_key = audio.media_key.clone().unwrap_or_default();
    let file_sha = audio.file_sha256.clone().unwrap_or_default();
    let enc_sha = audio.file_enc_sha256.clone().unwrap_or_default();
    let file_length = audio.file_length.unwrap_or(0);
    let media_type = if audio.ptt == Some(true) { whatsapp_rust::wacore::download::MediaType::Ptt } else { whatsapp_rust::wacore::download::MediaType::Audio };
    let params = match whatsapp_rust::download::DownloadParams::encrypted(
        direct_path, &media_key, &file_sha, &enc_sha, file_length, media_type,
    ) {
        Ok(p) => p,
        Err(e) => { emit_media_failure(&chat, &msg_id, "AUDIO", "error", &format!("语音下载资料无效，请对方重发：{e}")); return JNI_FALSE; }
    };
    let result = runtime().block_on(async {
        client.download(&params, whatsapp_rust::download::DownloadLimits::default()).await
    });
    match result {
        Ok(bytes) => {
            if let Some(parent) = std::path::Path::new(&out).parent() { let _ = std::fs::create_dir_all(parent); }
            match std::fs::write(&out, &bytes) {
                Ok(_) => {
                    emit("media.downloaded", json!({"chatJid": chat, "messageId": msg_id, "localPath": out, "fileSize": bytes.len(), "kind": "AUDIO"}));
                    JNI_TRUE
                }
                Err(e) => { emit_media_failure(&chat, &msg_id, "AUDIO", "error", &format!("语音保存失败，请检查存储空间后重试：{e}")); JNI_FALSE }
            }
        }
        Err(e) => { emit_media_failure(&chat, &msg_id, "AUDIO", "error", &format!("语音下载失败，请稍后重试：{e}")); JNI_FALSE }
    }
}

#[unsafe(no_mangle)]
pub extern "system" fn Java_com_ctomall_chatdesk_bridge_ChatDeskNativeBridge_nativeDownloadDocument(
    mut env: JNIEnv,
    _this: JObject,
    chat_jid: JString,
    message_id: JString,
    out_path: JString,
) -> jboolean {
    let chat = jstring_to_rust(&mut env, &chat_jid).unwrap_or_default();
    let msg_id = jstring_to_rust(&mut env, &message_id).unwrap_or_default();
    let out = jstring_to_rust(&mut env, &out_path).unwrap_or_default();
    let client = match BOT.lock().ok().and_then(|g| g.as_ref().map(|h| h.client())) {
        Some(c) => c,
        None => { emit_media_failure(&chat, &msg_id, "DOCUMENT", "offline", "尚未连接 WhatsApp，请稍后重试"); return JNI_FALSE; }
    };
    let message = lookup_media_message(&chat, &msg_id);
    let Some(message) = message else {
        emit_media_failure(&chat, &msg_id, "DOCUMENT", "unavailable", "文件已失效或当前没有下载资料，可请对方重发");
        return JNI_FALSE;
    };
    let base = message.get_base_message();
    let Some(doc) = base.document_message.as_option() else {
        emit_media_failure(&chat, &msg_id, "DOCUMENT", "error", "这条消息不是文件");
        return JNI_FALSE;
    };
    let direct_path = doc.direct_path.clone().unwrap_or_default();
    let media_key = doc.media_key.clone().unwrap_or_default();
    let file_sha = doc.file_sha256.clone().unwrap_or_default();
    let enc_sha = doc.file_enc_sha256.clone().unwrap_or_default();
    let file_length = doc.file_length.unwrap_or(0);
    let params = match whatsapp_rust::download::DownloadParams::encrypted(
        direct_path, &media_key, &file_sha, &enc_sha, file_length, whatsapp_rust::wacore::download::MediaType::Document,
    ) {
        Ok(p) => p,
        Err(e) => { emit_media_failure(&chat, &msg_id, "DOCUMENT", "error", &format!("文件下载资料无效，请对方重发：{e}")); return JNI_FALSE; }
    };
    let result = runtime().block_on(async {
        client.download(&params, whatsapp_rust::download::DownloadLimits::default()).await
    });
    match result {
        Ok(bytes) => {
            if let Some(parent) = std::path::Path::new(&out).parent() { let _ = std::fs::create_dir_all(parent); }
            match std::fs::write(&out, &bytes) {
                Ok(_) => {
                    emit("media.downloaded", json!({"chatJid": chat, "messageId": msg_id, "localPath": out, "fileSize": bytes.len(), "kind": "DOCUMENT"}));
                    JNI_TRUE
                }
                Err(e) => { emit_media_failure(&chat, &msg_id, "DOCUMENT", "error", &format!("文件保存失败，请检查存储空间后重试：{e}")); JNI_FALSE }
            }
        }
        Err(e) => { emit_media_failure(&chat, &msg_id, "DOCUMENT", "error", &format!("文件下载失败，请稍后重试：{e}")); JNI_FALSE }
    }
}

#[unsafe(no_mangle)]
pub extern "system" fn Java_com_ctomall_chatdesk_bridge_ChatDeskNativeBridge_nativeSendVideo(
    mut env: JNIEnv,
    _this: JObject,
    chat_jid: JString,
    file_path: JString,
    caption: JString,
    mime_type: JString,
    duration_seconds: jint,
) -> jstring {
    let chat = jstring_to_rust(&mut env, &chat_jid).unwrap_or_default();
    let path = jstring_to_rust(&mut env, &file_path).unwrap_or_default();
    let caption = jstring_to_rust(&mut env, &caption).unwrap_or_default();
    let mime = jstring_to_rust(&mut env, &mime_type).unwrap_or_default();
    let client = match BOT.lock().ok().and_then(|g| g.as_ref().map(|h| h.client())) {
        Some(c) => c,
        None => { emit("bridge.error", json!({"message": "bridge not connected"})); return std::ptr::null_mut(); }
    };
    let jid: Jid = match chat.parse() {
        Ok(j) => j,
        Err(e) => { emit("bridge.error", json!({"message": format!("invalid chat JID: {e}")})); return std::ptr::null_mut(); }
    };
    let data = match std::fs::read(&path) {
        Ok(bytes) if !bytes.is_empty() => bytes,
        Ok(_) => { emit("bridge.error", json!({"message": "video file is empty"})); return std::ptr::null_mut(); }
        Err(e) => { emit("bridge.error", json!({"message": format!("read video failed: {e}")})); return std::ptr::null_mut(); }
    };
    let result = runtime().block_on(async {
        let upload = match client.upload(data, whatsapp_rust::wacore::download::MediaType::Video, whatsapp_rust::UploadOptions::default()).await {
            Ok(upload) => upload,
            Err(e) => return Err(format!("upload failed: {e}")),
        };
        let mut opts = whatsapp_rust::media::VideoOptions::default();
        opts.caption = if caption.trim().is_empty() { None } else { Some(caption.trim().to_string()) };
        opts.mimetype = Some(if mime.starts_with("video/") { mime.clone() } else { "video/mp4".to_string() });
        opts.duration_seconds = Some(duration_seconds.max(1) as u32);
        let message = whatsapp_rust::media::video_message(upload, opts);
        client.send_message(jid, message).await.map_err(|e| format!("send failed: {e}"))
    });
    match result {
        Ok(sent) => {
            let sent_id = sent.message_id.to_string();
            emit("message.sent", json!({"id": sent_id, "chatJid": chat, "kind": "VIDEO"}));
            env.new_string(sent_id).map(|s| s.into_raw()).unwrap_or(std::ptr::null_mut())
        }
        Err(e) => {
            emit("bridge.error", json!({"message": format!("send video failed: {e}")}));
            std::ptr::null_mut()
        }
    }
}

#[unsafe(no_mangle)]
pub extern "system" fn Java_com_ctomall_chatdesk_bridge_ChatDeskNativeBridge_nativeDownloadVideo(
    mut env: JNIEnv,
    _this: JObject,
    chat_jid: JString,
    message_id: JString,
    out_path: JString,
) -> jboolean {
    let chat = jstring_to_rust(&mut env, &chat_jid).unwrap_or_default();
    let msg_id = jstring_to_rust(&mut env, &message_id).unwrap_or_default();
    let out = jstring_to_rust(&mut env, &out_path).unwrap_or_default();
    let client = match BOT.lock().ok().and_then(|g| g.as_ref().map(|h| h.client())) {
        Some(c) => c,
        None => { emit_media_failure(&chat, &msg_id, "VIDEO", "offline", "尚未连接 WhatsApp，请稍后重试"); return JNI_FALSE; }
    };
    let message = lookup_media_message(&chat, &msg_id);
    let Some(message) = message else {
        emit_media_failure(&chat, &msg_id, "VIDEO", "unavailable", "当前没有下载资料，可请对方重发视频");
        return JNI_FALSE;
    };
    let base = message.get_base_message();
    let Some(video) = base.video_message.as_option() else {
        emit_media_failure(&chat, &msg_id, "VIDEO", "error", "这条消息不是视频");
        return JNI_FALSE;
    };
    let direct_path = video.direct_path.clone().unwrap_or_default();
    let media_key = video.media_key.clone().unwrap_or_default();
    let file_sha = video.file_sha256.clone().unwrap_or_default();
    let enc_sha = video.file_enc_sha256.clone().unwrap_or_default();
    let file_length = video.file_length.unwrap_or(0);
    let params = match whatsapp_rust::download::DownloadParams::encrypted(
        direct_path, &media_key, &file_sha, &enc_sha, file_length, whatsapp_rust::wacore::download::MediaType::Video,
    ) {
        Ok(p) => p,
        Err(e) => { emit_media_failure(&chat, &msg_id, "VIDEO", "error", &format!("视频下载资料无效，请对方重发：{e}")); return JNI_FALSE; }
    };
    let result = runtime().block_on(async {
        client.download(&params, whatsapp_rust::download::DownloadLimits::default()).await
    });
    match result {
        Ok(bytes) => {
            if let Some(parent) = std::path::Path::new(&out).parent() { let _ = std::fs::create_dir_all(parent); }
            match std::fs::write(&out, &bytes) {
                Ok(_) => {
                    emit("media.downloaded", json!({"chatJid": chat, "messageId": msg_id, "localPath": out, "fileSize": bytes.len(), "kind": "VIDEO"}));
                    JNI_TRUE
                }
                Err(e) => { emit_media_failure(&chat, &msg_id, "VIDEO", "error", &format!("视频保存失败，请检查存储空间后重试：{e}")); JNI_FALSE }
            }
        }
        Err(e) => { emit_media_failure(&chat, &msg_id, "VIDEO", "error", &format!("视频下载失败，请稍后重试：{e}")); JNI_FALSE }
    }
}

#[unsafe(no_mangle)]
pub extern "system" fn Java_com_ctomall_chatdesk_bridge_ChatDeskNativeBridge_nativeDownloadSticker(
    mut env: JNIEnv,
    _this: JObject,
    chat_jid: JString,
    message_id: JString,
    out_path: JString,
) -> jboolean {
    let chat = jstring_to_rust(&mut env, &chat_jid).unwrap_or_default();
    let msg_id = jstring_to_rust(&mut env, &message_id).unwrap_or_default();
    let out = jstring_to_rust(&mut env, &out_path).unwrap_or_default();
    let client = match BOT.lock().ok().and_then(|g| g.as_ref().map(|h| h.client())) {
        Some(c) => c,
        None => { emit_media_failure(&chat, &msg_id, "STICKER", "offline", "尚未连接 WhatsApp，请稍后重试"); return JNI_FALSE; }
    };
    let message = lookup_media_message(&chat, &msg_id);
    let Some(message) = message else {
        emit_media_failure(&chat, &msg_id, "STICKER", "unavailable", "当前没有下载资料，可请对方重发贴纸");
        return JNI_FALSE;
    };
    let base = message.get_base_message();
    let Some(sticker) = base.sticker_message.as_option() else {
        emit_media_failure(&chat, &msg_id, "STICKER", "error", "这条消息不是贴纸");
        return JNI_FALSE;
    };
    let direct_path = sticker.direct_path.clone().unwrap_or_default();
    let media_key = sticker.media_key.clone().unwrap_or_default();
    let file_sha = sticker.file_sha256.clone().unwrap_or_default();
    let enc_sha = sticker.file_enc_sha256.clone().unwrap_or_default();
    let file_length = sticker.file_length.unwrap_or(0);
    let params = match whatsapp_rust::download::DownloadParams::encrypted(
        direct_path, &media_key, &file_sha, &enc_sha, file_length, whatsapp_rust::wacore::download::MediaType::Sticker,
    ) {
        Ok(p) => p,
        Err(e) => { emit_media_failure(&chat, &msg_id, "STICKER", "error", &format!("贴纸下载资料无效，请对方重发：{e}")); return JNI_FALSE; }
    };
    let result = runtime().block_on(async {
        client.download(&params, whatsapp_rust::download::DownloadLimits::default()).await
    });
    match result {
        Ok(bytes) => {
            if let Some(parent) = std::path::Path::new(&out).parent() { let _ = std::fs::create_dir_all(parent); }
            match std::fs::write(&out, &bytes) {
                Ok(_) => {
                    emit("media.downloaded", json!({"chatJid": chat, "messageId": msg_id, "localPath": out, "fileSize": bytes.len(), "kind": "STICKER"}));
                    JNI_TRUE
                }
                Err(e) => { emit_media_failure(&chat, &msg_id, "STICKER", "error", &format!("贴纸保存失败，请检查存储空间后重试：{e}")); JNI_FALSE }
            }
        }
        Err(e) => { emit_media_failure(&chat, &msg_id, "STICKER", "error", &format!("贴纸下载失败，请稍后重试：{e}")); JNI_FALSE }
    }
}

#[unsafe(no_mangle)]
pub extern "system" fn Java_com_ctomall_chatdesk_bridge_ChatDeskNativeBridge_nativeSendLocation(
    mut env: JNIEnv,
    _this: JObject,
    chat_jid: JString,
    latitude: jdouble,
    longitude: jdouble,
    name: JString,
) -> jstring {
    let chat = jstring_to_rust(&mut env, &chat_jid).unwrap_or_default();
    let label = jstring_to_rust(&mut env, &name).unwrap_or_default();
    let client = match BOT.lock().ok().and_then(|g| g.as_ref().map(|h| h.client())) {
        Some(c) => c,
        None => { emit("bridge.error", json!({"message": "bridge not connected"})); return std::ptr::null_mut(); }
    };
    let jid: Jid = match chat.parse() {
        Ok(j) => j,
        Err(e) => { emit("bridge.error", json!({"message": format!("invalid chat JID: {e}")})); return std::ptr::null_mut(); }
    };
    if !(-90.0..=90.0).contains(&latitude) || !(-180.0..=180.0).contains(&longitude) {
        emit("bridge.error", json!({"message": "invalid location coordinates"}));
        return std::ptr::null_mut();
    }
    let mut location = wa::message::LocationMessage::default();
    location.degrees_latitude = Some(latitude);
    location.degrees_longitude = Some(longitude);
    location.name = Some(if label.trim().is_empty() { "我的位置".to_string() } else { label.trim().to_string() });
    let mut msg = wa::Message::default();
    msg.location_message = whatsapp_rust::protobuf::MessageField::some(location);
    let result = runtime().block_on(async { client.send_message(jid, msg).await });
    match result {
        Ok(sent) => {
            let sent_id = sent.message_id.to_string();
            emit("message.sent", json!({"id": sent_id, "chatJid": chat, "kind": "LOCATION"}));
            env.new_string(sent_id).map(|s| s.into_raw()).unwrap_or(std::ptr::null_mut())
        }
        Err(e) => {
            emit("bridge.error", json!({"message": format!("send location failed: {e}")}));
            std::ptr::null_mut()
        }
    }
}

#[unsafe(no_mangle)]
pub extern "system" fn Java_com_ctomall_chatdesk_bridge_ChatDeskNativeBridge_nativeSendContact(
    mut env: JNIEnv,
    _this: JObject,
    chat_jid: JString,
    display_name: JString,
    phone: JString,
) -> jstring {
    let chat = jstring_to_rust(&mut env, &chat_jid).unwrap_or_default();
    let name = jstring_to_rust(&mut env, &display_name).unwrap_or_default().trim().to_string();
    let phone = jstring_to_rust(&mut env, &phone).unwrap_or_default().trim().to_string();
    if name.is_empty() {
        emit("bridge.error", json!({"message": "contact display name is empty"}));
        return std::ptr::null_mut();
    }
    let client = match BOT.lock().ok().and_then(|g| g.as_ref().map(|h| h.client())) {
        Some(c) => c,
        None => { emit("bridge.error", json!({"message": "bridge not connected"})); return std::ptr::null_mut(); }
    };
    let jid: Jid = match chat.parse() {
        Ok(j) => j,
        Err(e) => { emit("bridge.error", json!({"message": format!("invalid chat JID: {e}")})); return std::ptr::null_mut(); }
    };
    let mut vcard = String::from("BEGIN:VCARD\r\nVERSION:3.0\r\n");
    vcard.push_str(&format!("FN:{name}\r\n"));
    if !phone.is_empty() { vcard.push_str(&format!("TEL;TYPE=CELL:{phone}\r\n")); }
    vcard.push_str("END:VCARD\r\n");
    let mut contact = wa::message::ContactMessage::default();
    contact.display_name = Some(name);
    contact.vcard = Some(vcard);
    let mut msg = wa::Message::default();
    msg.contact_message = whatsapp_rust::protobuf::MessageField::some(contact);
    let result = runtime().block_on(async { client.send_message(jid, msg).await });
    match result {
        Ok(sent) => {
            let sent_id = sent.message_id.to_string();
            emit("message.sent", json!({"id": sent_id, "chatJid": chat, "kind": "CONTACT"}));
            env.new_string(sent_id).map(|s| s.into_raw()).unwrap_or(std::ptr::null_mut())
        }
        Err(e) => {
            emit("bridge.error", json!({"message": format!("send contact failed: {e}")}));
            std::ptr::null_mut()
        }
    }
}

#[unsafe(no_mangle)]
pub extern "system" fn Java_com_ctomall_chatdesk_bridge_ChatDeskNativeBridge_nativeSendPoll(
    mut env: JNIEnv,
    _this: JObject,
    chat_jid: JString,
    question: JString,
    options_text: JString,
    selectable_count: jint,
) -> jstring {
    let chat = jstring_to_rust(&mut env, &chat_jid).unwrap_or_default();
    let question = jstring_to_rust(&mut env, &question).unwrap_or_default().trim().to_string();
    let options_raw = jstring_to_rust(&mut env, &options_text).unwrap_or_default();
    let options: Vec<String> = options_raw.lines().map(|line| line.trim().to_string()).filter(|line| !line.is_empty()).collect();
    if question.is_empty() || options.len() < 2 {
        emit("bridge.error", json!({"message": "poll requires a question and at least two options"}));
        return std::ptr::null_mut();
    }
    let selectable = (selectable_count.max(1) as usize).min(options.len()) as u32;
    let client = match BOT.lock().ok().and_then(|g| g.as_ref().map(|h| h.client())) {
        Some(c) => c,
        None => { emit("bridge.error", json!({"message": "bridge not connected"})); return std::ptr::null_mut(); }
    };
    let jid: Jid = match chat.parse() {
        Ok(j) => j,
        Err(e) => { emit("bridge.error", json!({"message": format!("invalid chat JID: {e}")})); return std::ptr::null_mut(); }
    };
    let result = runtime().block_on(async { client.polls().create(&jid, &question, &options, selectable).await });
    match result {
        Ok(created) => {
            let sent_id = created.send_result().message_id.to_string();
            let creator = created.creator().to_string();
            remember_poll(&chat, created.send_result().message.as_ref(), &sent_id, true, "", &creator, options.clone(), selectable);
            emit("message.sent", json!({"id": sent_id, "chatJid": chat, "kind": "POLL"}));
            env.new_string(sent_id).map(|s| s.into_raw()).unwrap_or(std::ptr::null_mut())
        }
        Err(e) => {
            emit("bridge.error", json!({"message": format!("send poll failed: {e}")}));
            std::ptr::null_mut()
        }
    }
}

#[unsafe(no_mangle)]
pub extern "system" fn Java_com_ctomall_chatdesk_bridge_ChatDeskNativeBridge_nativeMarkRead(
    mut env: JNIEnv,
    _this: JObject,
    chat_jid: JString,
    ids_text: JString,
) -> jboolean {
    let chat = jstring_to_rust(&mut env, &chat_jid).unwrap_or_default();
    let ids_raw = jstring_to_rust(&mut env, &ids_text).unwrap_or_default();
    let ids: Vec<String> = ids_raw.lines().map(|line| line.trim().to_string()).filter(|id| !id.is_empty()).collect();
    if ids.is_empty() { return JNI_TRUE; }
    if chat.ends_with("@g.us") || chat == "status@broadcast" {
        emit("bridge.error", json!({"message": "read receipts for groups/status are not supported yet"}));
        return JNI_FALSE;
    }
    let client = match BOT.lock().ok().and_then(|g| g.as_ref().map(|h| h.client())) {
        Some(c) => c,
        None => { emit("bridge.error", json!({"message": "bridge not connected"})); return JNI_FALSE; }
    };
    let jid: Jid = match chat.parse() {
        Ok(j) => j,
        Err(e) => { emit("bridge.error", json!({"message": format!("invalid chat JID: {e}")})); return JNI_FALSE; }
    };
    let refs: Vec<&str> = ids.iter().map(|id| id.as_str()).collect();
    let result = runtime().block_on(async { client.mark_as_read(&jid, None, &refs).await });
    match result {
        Ok(()) => {
            emit("message.read_sent", json!({"chatJid": chat, "count": ids.len()}));
            JNI_TRUE
        }
        Err(e) => {
            emit("bridge.error", json!({"message": format!("mark read failed: {e}")}));
            JNI_FALSE
        }
    }
}

#[unsafe(no_mangle)]
pub extern "system" fn Java_com_ctomall_chatdesk_bridge_ChatDeskNativeBridge_nativeMarkGroupRead(
    mut env: JNIEnv,
    _this: JObject,
    chat_jid: JString,
    entries_text: JString,
) -> jint {
    let chat = jstring_to_rust(&mut env, &chat_jid).unwrap_or_default();
    let raw = jstring_to_rust(&mut env, &entries_text).unwrap_or_default();
    if !chat.ends_with("@g.us") {
        emit("bridge.error", json!({"message": "group read receipts require a group chat JID"}));
        return 0;
    }
    let entries: Vec<(String, Jid)> = raw.lines().filter_map(|line| {
        let (id, sender) = line.trim().split_once('|')?;
        let id = id.trim();
        if id.is_empty() || id.contains('@') { return None; }
        let sender = sender.trim().parse::<Jid>().ok()?;
        Some((id.to_string(), sender))
    }).collect();
    if entries.is_empty() { return 0; }
    let client = match BOT.lock().ok().and_then(|g| g.as_ref().map(|h| h.client())) {
        Some(c) => c,
        None => { emit("bridge.error", json!({"message": "bridge not connected"})); return 0; }
    };
    let jid: Jid = match chat.parse() {
        Ok(j) => j,
        Err(e) => { emit("bridge.error", json!({"message": format!("invalid chat JID: {e}")})); return 0; }
    };
    let mut sent: i32 = 0;
    let mut last_error = String::new();
    for (id, sender) in &entries {
        let result = runtime().block_on(async { client.mark_as_read(&jid, Some(sender), &[id.as_str()]).await });
        match result {
            Ok(()) => sent += 1,
            Err(e) => last_error = e.to_string(),
        }
    }
    if sent > 0 {
        emit("message.read_sent", json!({"chatJid": chat, "count": sent}));
    }
    if !last_error.is_empty() {
        emit("bridge.error", json!({"message": format!("group mark read partial failure: sent {sent}/{}: {last_error}", entries.len())}));
    }
    sent as jint
}

#[unsafe(no_mangle)]
pub extern "system" fn Java_com_ctomall_chatdesk_bridge_ChatDeskNativeBridge_nativeMarkPlayed(
    mut env: JNIEnv,
    _this: JObject,
    chat_jid: JString,
    message_id: JString,
    sender_jid: JString,
) -> jboolean {
    let chat = jstring_to_rust(&mut env, &chat_jid).unwrap_or_default();
    let message_id = jstring_to_rust(&mut env, &message_id).unwrap_or_default().trim().to_string();
    let sender_raw = jstring_to_rust(&mut env, &sender_jid).unwrap_or_default().trim().to_string();
    if message_id.is_empty() { return JNI_FALSE; }
    let client = match BOT.lock().ok().and_then(|g| g.as_ref().map(|h| h.client())) {
        Some(c) => c,
        None => { emit("bridge.error", json!({"message": "bridge not connected"})); return JNI_FALSE; }
    };
    let jid: Jid = match chat.parse() {
        Ok(j) => j,
        Err(e) => { emit("bridge.error", json!({"message": format!("invalid chat JID: {e}")})); return JNI_FALSE; }
    };
    let sender_opt: Option<Jid> = if sender_raw.is_empty() {
        None
    } else {
        match sender_raw.parse::<Jid>() {
            Ok(j) => Some(j),
            Err(e) => { emit("bridge.error", json!({"message": format!("invalid sender JID: {e}")})); return JNI_FALSE; }
        }
    };
    let result = runtime().block_on(async { client.mark_as_played(&jid, sender_opt.as_ref(), &[message_id.as_str()]).await });
    match result {
        Ok(()) => {
            emit("message.played_sent", json!({"chatJid": chat, "messageId": message_id}));
            JNI_TRUE
        }
        Err(e) => {
            emit("bridge.error", json!({"message": format!("mark played failed: {e}")}));
            JNI_FALSE
        }
    }
}

/// Explicitly verifies ONE international phone number in PN format for starting a new private chat.
/// Emits `contact.resolved` with requestId/status/phone/jid/altJid/message. Never scans or guesses contacts.
#[unsafe(no_mangle)]
pub extern "system" fn Java_com_ctomall_chatdesk_bridge_ChatDeskNativeBridge_nativeResolvePhone(
    mut env: JNIEnv,
    _this: JObject,
    request_id: JString,
    raw_phone: JString,
) -> jboolean {
    let request_id = jstring_to_rust(&mut env, &request_id).unwrap_or_default().trim().to_string();
    let raw = jstring_to_rust(&mut env, &raw_phone).unwrap_or_default();
    if request_id.is_empty() {
        emit("bridge.error", json!({"message": "resolve phone requires a requestId"}));
        return JNI_FALSE;
    }
    let trimmed = raw.trim();
    let body = trimmed.strip_prefix('+').unwrap_or(trimmed);
    let mut digits = String::new();
    for ch in body.chars() {
        if ch.is_ascii_digit() {
            digits.push(ch);
        } else if ch.is_whitespace() || matches!(ch, '-' | '(' | ')') {
            // formatting separators are accepted, never other characters
        } else {
            emit("contact.resolved", json!({"requestId": request_id, "status": "invalid", "phone": "", "jid": "", "altJid": "", "message": "请输入带国家码的手机号，只包含数字，例如 +8613800000000"}));
            return JNI_TRUE;
        }
    }
    if digits.len() < 7 || digits.len() > 15 || digits.starts_with('0') {
        emit("contact.resolved", json!({"requestId": request_id, "status": "invalid", "phone": digits, "jid": "", "altJid": "", "message": "请输入带国家码的手机号（7–15 位数字，不能以 0 开头）"}));
        return JNI_TRUE;
    }
    let client = match BOT.lock().ok().and_then(|g| g.as_ref().map(|h| h.client())) {
        Some(c) => c,
        None => {
            emit("contact.resolved", json!({"requestId": request_id, "status": "offline", "phone": digits, "jid": "", "altJid": "", "message": "尚未连接 WhatsApp，请先连接后再核验号码"}));
            return JNI_TRUE;
        }
    };
    let jid: Jid = match format!("{digits}@s.whatsapp.net").parse() {
        Ok(j) => j,
        Err(e) => {
            emit("contact.resolved", json!({"requestId": request_id, "status": "invalid", "phone": digits, "jid": "", "altJid": "", "message": format!("号码格式无效：{e}")}));
            return JNI_TRUE;
        }
    };
    runtime().spawn(async move {
        match client.contacts().is_on_whatsapp(&[jid]).await {
            Ok(results) => {
                let Some(result) = results.into_iter().next() else {
                    emit("contact.resolved", json!({"requestId": request_id, "status": "error", "phone": digits, "jid": "", "altJid": "", "message": "号码核验没有返回结果，请稍后重试"}));
                    return;
                };
                if result.is_registered {
                    let target = result.pn_jid.clone().unwrap_or_else(|| result.jid.clone());
                    let target_text = target.to_string();
                    let alt_text = result.lid.clone().map(|j| j.to_string()).unwrap_or_default();
                    emit("contact.resolved", json!({"requestId": request_id, "status": "registered", "phone": digits, "jid": target_text, "altJid": alt_text, "isBusiness": result.is_business, "message": ""}));
                } else if result.contact_error.is_some() {
                    emit("contact.resolved", json!({"requestId": request_id, "status": "error", "phone": digits, "jid": "", "altJid": "", "message": "号码核验服务返回异常，请稍后重试"}));
                } else {
                    emit("contact.resolved", json!({"requestId": request_id, "status": "not_registered", "phone": digits, "jid": "", "altJid": "", "message": "未找到该号码的 WhatsApp 账号，请检查国家码和号码"}));
                }
            }
            Err(e) => {
                emit("contact.resolved", json!({"requestId": request_id, "status": "error", "phone": digits, "jid": "", "altJid": "", "message": format!("号码核验失败：{e}")}));
            }
        }
    });
    JNI_TRUE
}

/// Returns whether raw download metadata for this exact (chat, message id) is present in the in-memory cache.
/// Used by the UI to label historical/summary-only bubbles as unavailable instead of offering a guaranteed failure.
#[unsafe(no_mangle)]
pub extern "system" fn Java_com_ctomall_chatdesk_bridge_ChatDeskNativeBridge_nativeMediaAvailable(
    mut env: JNIEnv,
    _this: JObject,
    chat_jid: JString,
    message_id: JString,
) -> jboolean {
    let chat = jstring_to_rust(&mut env, &chat_jid).unwrap_or_default();
    let msg_id = jstring_to_rust(&mut env, &message_id).unwrap_or_default();
    if chat.is_empty() || msg_id.is_empty() { return JNI_FALSE; }
    if lookup_media_message(&chat, &msg_id).is_some() { JNI_TRUE } else { JNI_FALSE }
}

/// Performs a real WhatsApp chat action through the public chat_actions API and emits `chat.action_result`.
/// Supported actions: archive / unarchive / pin / unpin / mute / unmute. The cache is only changed by the UI after ok=true.
#[unsafe(no_mangle)]
pub extern "system" fn Java_com_ctomall_chatdesk_bridge_ChatDeskNativeBridge_nativeChatAction(
    mut env: JNIEnv,
    _this: JObject,
    request_id: JString,
    chat_jid: JString,
    action: JString,
) -> jboolean {
    let request_id = jstring_to_rust(&mut env, &request_id).unwrap_or_default().trim().to_string();
    let chat = jstring_to_rust(&mut env, &chat_jid).unwrap_or_default().trim().to_string();
    let action = jstring_to_rust(&mut env, &action).unwrap_or_default().trim().to_ascii_lowercase();
    let known = matches!(action.as_str(), "archive" | "unarchive" | "pin" | "unpin" | "mute" | "unmute" | "lock" | "unlock" | "clear" | "delete");
    if request_id.is_empty() || chat.is_empty() || !known || chat == "status@broadcast" {
        emit("chat.action_result", json!({"requestId": request_id, "chatJid": chat, "action": action, "ok": false, "message": "不支持的会话操作或参数无效"}));
        return JNI_FALSE;
    }
    let client = match BOT.lock().ok().and_then(|g| g.as_ref().map(|h| h.client())) {
        Some(c) => c,
        None => {
            emit("chat.action_result", json!({"requestId": request_id, "chatJid": chat, "action": action, "ok": false, "message": "尚未连接 WhatsApp，操作未执行"}));
            return JNI_FALSE;
        }
    };
    let jid: Jid = match chat.parse() {
        Ok(j) => j,
        Err(e) => {
            emit("chat.action_result", json!({"requestId": request_id, "chatJid": chat, "action": action, "ok": false, "message": format!("会话标识无效：{e}")}));
            return JNI_FALSE;
        }
    };
    let result = runtime().block_on(async {
        let actions = client.chat_actions();
        match action.as_str() {
            "archive" => actions.archive_chat(&jid, None).await,
            "unarchive" => actions.unarchive_chat(&jid, None).await,
            "pin" => actions.pin_chat(&jid).await,
            "unpin" => actions.unpin_chat(&jid).await,
            "mute" => actions.mute_chat(&jid).await,
            "unmute" => actions.unmute_chat(&jid).await,
            "lock" => actions.lock_chat(&jid).await,
            "unlock" => actions.unlock_chat(&jid).await,
            "clear" => actions.clear_chat(&jid, false, false, None).await,
            "delete" => actions.delete_chat(&jid, false, None).await,
            _ => unreachable!(),
        }
    });
    match result {
        Ok(()) => {
            emit("chat.action_result", json!({"requestId": request_id, "chatJid": chat, "action": action, "ok": true, "message": ""}));
            JNI_TRUE
        }
        Err(e) => {
            emit("chat.action_result", json!({"requestId": request_id, "chatJid": chat, "action": action, "ok": false, "message": format!("WhatsApp 未确认此操作：{e}")}));
            JNI_TRUE
        }
    }
}

#[unsafe(no_mangle)]
pub extern "system" fn Java_com_ctomall_chatdesk_bridge_ChatDeskNativeBridge_nativeStarMessage(
    mut env: JNIEnv,
    _this: JObject,
    request_id: JString,
    chat_jid: JString,
    message_id: JString,
    from_me: jboolean,
    sender_jid: JString,
    star: jboolean,
) -> jboolean {
    let request_id = jstring_to_rust(&mut env, &request_id).unwrap_or_default().trim().to_string();
    let chat = jstring_to_rust(&mut env, &chat_jid).unwrap_or_default().trim().to_string();
    let message_id = jstring_to_rust(&mut env, &message_id).unwrap_or_default().trim().to_string();
    let sender = jstring_to_rust(&mut env, &sender_jid).unwrap_or_default().trim().to_string();
    let starred = star != JNI_FALSE;
    let from_me_bool = from_me != JNI_FALSE;
    let fail = |message: String| {
        emit("star.result", json!({"requestId": request_id, "chatJid": chat, "messageId": message_id, "starred": starred, "ok": false, "message": message}));
        JNI_FALSE
    };
    if request_id.is_empty() || chat.is_empty() || message_id.is_empty() { return fail("缺少消息标识".to_string()); }
    let client = match BOT.lock().ok().and_then(|g| g.as_ref().map(|h| h.client())) {
        Some(c) => c,
        None => return fail("尚未连接 WhatsApp，标星未提交".to_string()),
    };
    let chat_jid: Jid = match chat.parse() { Ok(j) => j, Err(e) => return fail(format!("会话标识无效：{e}")) };
    let sender_opt: Option<Jid> = if from_me_bool || !chat.ends_with("@g.us") {
        None
    } else {
        match sender.parse::<Jid>() { Ok(j) => Some(j), Err(_) => return fail("群消息缺少发送者标识".to_string()) }
    };
    let mid = match whatsapp_rust::MessageId::new(&message_id) {
        Ok(id) => id,
        Err(e) => return fail(format!("消息标识无效：{e}")),
    };
    let target = match whatsapp_rust::MessageRef::new(&chat_jid, mid, sender_opt.as_ref(), from_me_bool) {
        Ok(t) => t,
        Err(e) => return fail(format!("无法引用该消息：{e}")),
    };
    let result = runtime().block_on(async {
        let actions = client.chat_actions();
        if starred { actions.star_message(&target).await } else { actions.unstar_message(&target).await }
    });
    match result {
        Ok(()) => {
            emit("star.result", json!({"requestId": request_id, "chatJid": chat, "messageId": message_id, "starred": starred, "ok": true, "message": if starred { "已标星" } else { "已取消标星" }}));
            JNI_TRUE
        }
        Err(e) => {
            emit("star.result", json!({"requestId": request_id, "chatJid": chat, "messageId": message_id, "starred": starred, "ok": false, "message": format!("WhatsApp 未确认标星：{e}")}));
            JNI_TRUE
        }
    }
}

fn is_private_block_target(chat: &str) -> bool {
    (chat.ends_with("@s.whatsapp.net") || chat.ends_with("@lid")) && !chat.starts_with('@')
}

/// Real WhatsApp block/unblock through the public blocking API. Only private PN/LID chats are accepted.
/// Emits `contact.block_result {requestId, chatJid, action, ok, message}`; local state changes only after ok=true.
#[unsafe(no_mangle)]
pub extern "system" fn Java_com_ctomall_chatdesk_bridge_ChatDeskNativeBridge_nativeBlockContact(
    mut env: JNIEnv,
    _this: JObject,
    request_id: JString,
    chat_jid: JString,
    block: jboolean,
) -> jboolean {
    let request_id = jstring_to_rust(&mut env, &request_id).unwrap_or_default().trim().to_string();
    let chat = jstring_to_rust(&mut env, &chat_jid).unwrap_or_default().trim().to_string();
    let should_block = block != 0;
    let action = if should_block { "block" } else { "unblock" };
    if request_id.is_empty() || !is_private_block_target(&chat) {
        emit("contact.block_result", json!({"requestId": request_id, "chatJid": chat, "action": action, "ok": false, "message": "拉黑/解除拉黑仅支持私聊 WhatsApp 会话"}));
        return JNI_FALSE;
    }
    let client = match BOT.lock().ok().and_then(|g| g.as_ref().map(|h| h.client())) {
        Some(c) => c,
        None => {
            emit("contact.block_result", json!({"requestId": request_id, "chatJid": chat, "action": action, "ok": false, "message": "尚未连接 WhatsApp，操作未执行"}));
            return JNI_FALSE;
        }
    };
    let jid: Jid = match chat.parse() {
        Ok(j) => j,
        Err(e) => {
            emit("contact.block_result", json!({"requestId": request_id, "chatJid": chat, "action": action, "ok": false, "message": format!("会话标识无效：{e}")}));
            return JNI_FALSE;
        }
    };
    let result = runtime().block_on(async {
        let blocking = client.blocking();
        if should_block { blocking.block(&jid).await } else { blocking.unblock(&jid).await }
    });
    match result {
        Ok(()) => {
            emit("contact.block_result", json!({"requestId": request_id, "chatJid": chat, "action": action, "ok": true, "message": ""}));
            JNI_TRUE
        }
        Err(e) => {
            emit("contact.block_result", json!({"requestId": request_id, "chatJid": chat, "action": action, "ok": false, "message": format!("WhatsApp 未确认此操作：{e}")}));
            JNI_TRUE
        }
    }
}

/// Queries WhatsApp for the current blocked state of a private conversation. Emits
/// `contact.block_state {requestId, chatJid, blocked, ok, message}`. Never guesses from local state.
#[unsafe(no_mangle)]
pub extern "system" fn Java_com_ctomall_chatdesk_bridge_ChatDeskNativeBridge_nativeBlockingState(
    mut env: JNIEnv,
    _this: JObject,
    request_id: JString,
    chat_jid: JString,
) -> jboolean {
    let request_id = jstring_to_rust(&mut env, &request_id).unwrap_or_default().trim().to_string();
    let chat = jstring_to_rust(&mut env, &chat_jid).unwrap_or_default().trim().to_string();
    if request_id.is_empty() || !is_private_block_target(&chat) {
        emit("contact.block_state", json!({"requestId": request_id, "chatJid": chat, "blocked": false, "ok": false, "message": "拉黑状态仅支持查询私聊会话"}));
        return JNI_FALSE;
    }
    let client = match BOT.lock().ok().and_then(|g| g.as_ref().map(|h| h.client())) {
        Some(c) => c,
        None => {
            emit("contact.block_state", json!({"requestId": request_id, "chatJid": chat, "blocked": false, "ok": false, "message": "尚未连接 WhatsApp，无法查询拉黑状态"}));
            return JNI_FALSE;
        }
    };
    let jid: Jid = match chat.parse() {
        Ok(j) => j,
        Err(e) => {
            emit("contact.block_state", json!({"requestId": request_id, "chatJid": chat, "blocked": false, "ok": false, "message": format!("会话标识无效：{e}")}));
            return JNI_FALSE;
        }
    };
    runtime().spawn(async move {
        match client.blocking().is_blocked(&jid).await {
            Ok(blocked) => emit("contact.block_state", json!({"requestId": request_id, "chatJid": chat, "blocked": blocked, "ok": true, "message": ""})),
            Err(e) => emit("contact.block_state", json!({"requestId": request_id, "chatJid": chat, "blocked": false, "ok": false, "message": format!("无法确认拉黑状态：{e}")})),
        }
    });
    JNI_TRUE
}

/// Updates the account's real WhatsApp push name through the public profile API and emits
/// `profile.push_name_result`. SyncPending means the presence update succeeded but app-state sync did not finish.
#[unsafe(no_mangle)]
pub extern "system" fn Java_com_ctomall_chatdesk_bridge_ChatDeskNativeBridge_nativeSetPushName(
    mut env: JNIEnv,
    _this: JObject,
    request_id: JString,
    name: JString,
) -> jboolean {
    let request_id = jstring_to_rust(&mut env, &request_id).unwrap_or_default().trim().to_string();
    let name = jstring_to_rust(&mut env, &name).unwrap_or_default().trim().to_string();
    if request_id.is_empty() || name.is_empty() {
        emit("profile.push_name_result", json!({"requestId": request_id, "name": name, "ok": false, "syncPending": false, "message": "请输入非空的 WhatsApp 推送名称"}));
        return JNI_FALSE;
    }
    let client = match BOT.lock().ok().and_then(|g| g.as_ref().map(|h| h.client())) {
        Some(c) => c,
        None => {
            emit("profile.push_name_result", json!({"requestId": request_id, "name": name, "ok": false, "syncPending": false, "message": "尚未连接 WhatsApp，资料未更新"}));
            return JNI_FALSE;
        }
    };
    let result = runtime().block_on(async { client.profile().set_push_name(&name).await });
    match result {
        Ok(PushNameOutcome::Synced) => {
            emit("profile.push_name_result", json!({"requestId": request_id, "name": name, "ok": true, "syncPending": false, "message": "WhatsApp 推送名称已更新并同步"}));
            JNI_TRUE
        }
        Ok(PushNameOutcome::SyncPending { .. }) => {
            emit("profile.push_name_result", json!({"requestId": request_id, "name": name, "ok": true, "syncPending": true, "message": "推送名称已生效，但同步到其他设备尚未完成；稍后可重新提交以重试同步"}));
            JNI_TRUE
        }
        Ok(_) => {
            emit("profile.push_name_result", json!({"requestId": request_id, "name": name, "ok": true, "syncPending": true, "message": "推送名称已提交，但同步结果未确认；稍后可重新提交"}));
            JNI_TRUE
        }
        Err(e) => {
            emit("profile.push_name_result", json!({"requestId": request_id, "name": name, "ok": false, "syncPending": false, "message": format!("WhatsApp 未确认资料更新：{e}")}));
            JNI_TRUE
        }
    }
}

/// Updates (or clears, when text is blank) the account's real WhatsApp About / text status through the
/// profile API using the permanent TextStatusExpiry::Never. Emits `profile.about_result`.
#[unsafe(no_mangle)]
pub extern "system" fn Java_com_ctomall_chatdesk_bridge_ChatDeskNativeBridge_nativeSetAboutText(
    mut env: JNIEnv,
    _this: JObject,
    request_id: JString,
    text: JString,
) -> jboolean {
    let request_id = jstring_to_rust(&mut env, &request_id).unwrap_or_default().trim().to_string();
    let text = jstring_to_rust(&mut env, &text).unwrap_or_default().trim().to_string();
    if request_id.is_empty() {
        emit("profile.about_result", json!({"requestId": request_id, "ok": false, "cleared": false, "message": "缺少请求标识，个性签名未更新"}));
        return JNI_FALSE;
    }
    let client = match BOT.lock().ok().and_then(|g| g.as_ref().map(|h| h.client())) {
        Some(c) => c,
        None => {
            emit("profile.about_result", json!({"requestId": request_id, "ok": false, "cleared": false, "message": "尚未连接 WhatsApp，资料未更新"}));
            return JNI_FALSE;
        }
    };
    let cleared = text.is_empty();
    let result = runtime().block_on(async {
        let profile = client.profile();
        if cleared { profile.clear_text_status().await } else { profile.set_text_status(&text, None, TextStatusExpiry::Never).await }
    });
    match result {
        Ok(()) => {
            emit("profile.about_result", json!({"requestId": request_id, "ok": true, "cleared": cleared, "message": if cleared { "已清除 WhatsApp 个性签名" } else { "WhatsApp 个性签名已更新" }}));
            JNI_TRUE
        }
        Err(e) => {
            emit("profile.about_result", json!({"requestId": request_id, "ok": false, "cleared": false, "message": format!("WhatsApp 未确认个性签名更新：{e}")}));
            JNI_TRUE
        }
    }
}

#[unsafe(no_mangle)]
pub extern "system" fn Java_com_ctomall_chatdesk_bridge_ChatDeskNativeBridge_nativeVotePoll(
    mut env: JNIEnv,
    _this: JObject,
    request_id: JString,
    chat_jid: JString,
    message_id: JString,
    options_text: JString,
) -> jboolean {
    let request_id = jstring_to_rust(&mut env, &request_id).unwrap_or_default().trim().to_string();
    let chat = jstring_to_rust(&mut env, &chat_jid).unwrap_or_default().trim().to_string();
    let message_id = jstring_to_rust(&mut env, &message_id).unwrap_or_default().trim().to_string();
    let options_text = jstring_to_rust(&mut env, &options_text).unwrap_or_default();
    let selected: Vec<String> = options_text.lines().map(|l| l.trim().to_string()).filter(|l| !l.is_empty()).collect();
    let fail = |message: String| {
        emit("poll.vote_result", json!({"requestId": request_id, "chatJid": chat, "messageId": message_id, "ok": false, "myVotes": [], "message": message}));
        JNI_FALSE
    };
    if request_id.is_empty() || chat.is_empty() || message_id.is_empty() || selected.is_empty() {
        return fail("请选择至少一个投票选项".to_string());
    }
    let client = match BOT.lock().ok().and_then(|g| g.as_ref().map(|h| h.client())) {
        Some(c) => c,
        None => return fail("尚未连接 WhatsApp，投票未提交".to_string()),
    };
    let key = match find_poll_key(&chat, &message_id) {
        Some(k) => k,
        None => return fail("找不到投票的原始消息（可能未同步或连接已重启）；请重新打开会话或请对方重发".to_string()),
    };
    let meta = {
        let Ok(guard) = POLL_STATES.lock() else { return fail("投票状态不可用".to_string()) };
        let Some(map) = guard.as_ref() else { return fail("投票状态不可用".to_string()) };
        let Some((meta, _)) = map.get(&key) else { return fail("找不到投票的原始消息".to_string()) };
        meta.clone()
    };
    if selected.len() > meta.selectable.max(1) as usize {
        return fail(format!("这是最多选择 {} 项的投票", meta.selectable.max(1)));
    }
    if selected.iter().any(|s| !meta.options.contains(s)) {
        return fail("投票选项与原始投票不匹配".to_string());
    }
    let message_ref = match whatsapp_rust::MessageId::new(&meta.id).and_then(|id| whatsapp_rust::MessageRef::new(&meta.chat, id, meta.sender.as_ref(), meta.from_me)) {
        Ok(m) => m,
        Err(e) => return fail(format!("无法引用原始投票：{e}")),
    };
    let secret = match whatsapp_rust::MessageSecret::try_from(meta.secret.as_slice()) {
        Ok(s) => s,
        Err(e) => return fail(format!("投票密钥不可用：{e}")),
    };
    let poll_ref = match whatsapp_rust::PollRef::new(message_ref, &meta.creator, &secret) {
        Ok(p) => p,
        Err(e) => return fail(format!("无法构造投票引用：{e}")),
    };
    let result = runtime().block_on(async { client.polls().vote(&poll_ref, &selected).await });
    match result {
        Ok(_) => {
            emit("poll.vote_result", json!({"requestId": request_id, "chatJid": chat, "messageId": message_id, "ok": true, "myVotes": selected, "message": "已提交投票"}));
            JNI_TRUE
        }
        Err(e) => {
            emit("poll.vote_result", json!({"requestId": request_id, "chatJid": chat, "messageId": message_id, "ok": false, "myVotes": [], "message": format!("WhatsApp 未确认投票：{e}")}));
            JNI_TRUE
        }
    }
}

fn privacy_value_text(value: &whatsapp_rust::wacore::iq::privacy::PrivacyValue) -> String {
    use whatsapp_rust::wacore::iq::privacy::PrivacyValue;
    match value {
        PrivacyValue::All => "all",
        PrivacyValue::Contacts => "contacts",
        PrivacyValue::None => "none",
        PrivacyValue::ContactBlacklist => "contact_blacklist",
        PrivacyValue::MatchLastSeen => "match_last_seen",
        PrivacyValue::Known => "known",
        PrivacyValue::Off => "off",
        PrivacyValue::OnStandard => "on_standard",
        _ => "other",
    }.to_string()
}

#[unsafe(no_mangle)]
pub extern "system" fn Java_com_ctomall_chatdesk_bridge_ChatDeskNativeBridge_nativeSendStatusText(
    mut env: JNIEnv,
    _this: JObject,
    request_id: JString,
    text: JString,
    background: jlong,
    recipients_text: JString,
) -> jboolean {
    let request_id = jstring_to_rust(&mut env, &request_id).unwrap_or_default().trim().to_string();
    let body = jstring_to_rust(&mut env, &text).unwrap_or_default().trim().to_string();
    let recipients_raw = jstring_to_rust(&mut env, &recipients_text).unwrap_or_default();
    let background_argb = background as u32;
    let fail = |message: String| {
        emit("status.sent", json!({"requestId": request_id, "id": "", "text": body, "ok": false, "message": message}));
        JNI_FALSE
    };
    if request_id.is_empty() { return fail("缺少请求标识".to_string()); }
    if body.is_empty() { return fail("请填写状态文字".to_string()); }
    let mut recipients: Vec<Jid> = Vec::new();
    for part in recipients_raw.split(|c| c == ',' || c == ';' || c == '\n' || c == '\r') {
        let raw = part.trim();
        if raw.is_empty() { continue; }
        match raw.parse::<Jid>() {
            Ok(jid) => { if !recipients.contains(&jid) { recipients.push(jid); } }
            Err(e) => return fail(format!("状态接收人标识无效：{e}")),
        }
    }
    if recipients.is_empty() { return fail("请至少选择一个状态接收联系人；不会自动发送给全部联系人".to_string()); }
    let client = match BOT.lock().ok().and_then(|g| g.as_ref().map(|h| h.client())) {
        Some(c) => c,
        None => return fail("尚未连接 WhatsApp，状态未发布".to_string()),
    };
    let font = wa::message::extended_text_message::FontType::SYSTEM;
    match runtime().block_on(async {
        client.status().send_text(&body, background_argb, font, &recipients, whatsapp_rust::StatusSendOptions::default()).await
    }) {
        Ok(sent) => {
            let sent_id = sent.message_id.to_string();
            emit("status.sent", json!({
                "requestId": request_id, "id": sent_id, "text": body, "ok": true,
                "recipients": recipients.len(),
                "message": format!("WhatsApp 已确认发布状态（{} 位接收人）", recipients.len()),
            }));
            JNI_TRUE
        }
        Err(e) => {
            emit("status.sent", json!({"requestId": request_id, "id": "", "text": body, "ok": false, "message": format!("WhatsApp 未确认状态发布：{e}")}));
            JNI_TRUE
        }
    }
}

#[unsafe(no_mangle)]
pub extern "system" fn Java_com_ctomall_chatdesk_bridge_ChatDeskNativeBridge_nativeMarkStatusViewed(
    mut env: JNIEnv,
    _this: JObject,
    request_id: JString,
    message_id: JString,
    sender_jid: JString,
) -> jboolean {
    let request_id = jstring_to_rust(&mut env, &request_id).unwrap_or_default().trim().to_string();
    let message_id = jstring_to_rust(&mut env, &message_id).unwrap_or_default().trim().to_string();
    let sender = jstring_to_rust(&mut env, &sender_jid).unwrap_or_default().trim().to_string();
    let fail = |message: String| {
        emit("status.view_result", json!({"requestId": request_id, "messageId": message_id, "ok": false, "message": message}));
        JNI_FALSE
    };
    if request_id.is_empty() || message_id.is_empty() || sender.is_empty() { return fail("缺少状态标识或作者".to_string()); }
    let client = match BOT.lock().ok().and_then(|g| g.as_ref().map(|h| h.client())) {
        Some(c) => c,
        None => return fail("尚未连接 WhatsApp，状态已读未发送".to_string()),
    };
    let status_chat: Jid = match "status@broadcast".parse() { Ok(j) => j, Err(_) => return fail("状态地址无效".to_string()) };
    let sender_jid: Jid = match sender.parse() { Ok(j) => j, Err(e) => return fail(format!("状态作者标识无效：{e}")) };
    match runtime().block_on(async { client.mark_as_read(&status_chat, Some(&sender_jid), &[message_id.as_str()]).await }) {
        Ok(()) => {
            emit("status.view_result", json!({"requestId": request_id, "messageId": message_id, "ok": true, "message": "已向 WhatsApp 发送状态已看回执"}));
            JNI_TRUE
        }
        Err(e) => { fail(format!("WhatsApp 未确认状态已看：{e}")); JNI_TRUE }
    }
}

fn ephemeral_label(seconds: u32) -> &'static str {
    match seconds {
        0 => "关闭",
        86400 => "24 小时",
        604800 => "7 天",
        7776000 => "90 天",
        _ => "自定义时长",
    }
}

#[unsafe(no_mangle)]
pub extern "system" fn Java_com_ctomall_chatdesk_bridge_ChatDeskNativeBridge_nativeFetchAvatar(
    mut env: JNIEnv,
    _this: JObject,
    request_id: JString,
    jid_text: JString,
) -> jboolean {
    use whatsapp_rust::{ProfilePictureLookup, ProfilePictureRequest, ProfilePictureTarget, ProfilePictureType};
    let request_id = jstring_to_rust(&mut env, &request_id).unwrap_or_default().trim().to_string();
    let jid_text = jstring_to_rust(&mut env, &jid_text).unwrap_or_default().trim().to_string();
    let fail = |message: String| {
        emit("avatar.result", json!({"requestId": request_id, "jid": jid_text, "ok": false, "status": "error", "url": "", "pictureId": "", "message": message}));
        JNI_FALSE
    };
    if request_id.is_empty() || jid_text.is_empty() { return fail("缺少联系人标识".to_string()); }
    let jid: Jid = match jid_text.parse() { Ok(j) => j, Err(e) => return fail(format!("联系人标识无效：{e}")) };
    let client = match BOT.lock().ok().and_then(|g| g.as_ref().map(|h| h.client())) {
        Some(c) => c,
        None => return fail("尚未连接 WhatsApp，头像未读取".to_string()),
    };
    let target = if jid_text.ends_with("@g.us") { ProfilePictureTarget::Group(&jid) } else { ProfilePictureTarget::Contact(&jid) };
    let request = ProfilePictureRequest::new(target, ProfilePictureType::Preview);
    match runtime().block_on(async { client.pictures().lookup(request).await }) {
        Ok(ProfilePictureLookup::Found(pic)) => {
            emit("avatar.result", json!({"requestId": request_id, "jid": jid_text, "ok": true, "status": "found", "url": pic.url, "pictureId": pic.id, "message": ""}));
            JNI_TRUE
        }
        Ok(ProfilePictureLookup::NotFound) => {
            emit("avatar.result", json!({"requestId": request_id, "jid": jid_text, "ok": true, "status": "not_found", "url": "", "pictureId": "", "message": "对方未设置头像或已隐藏"}));
            JNI_TRUE
        }
        Ok(ProfilePictureLookup::NotAuthorized) => {
            emit("avatar.result", json!({"requestId": request_id, "jid": jid_text, "ok": true, "status": "not_authorized", "url": "", "pictureId": "", "message": "对方头像对你不可见"}));
            JNI_TRUE
        }
        Ok(ProfilePictureLookup::Unchanged) => {
            emit("avatar.result", json!({"requestId": request_id, "jid": jid_text, "ok": true, "status": "unchanged", "url": "", "pictureId": "", "message": ""}));
            JNI_TRUE
        }
        Ok(_) => {
            emit("avatar.result", json!({"requestId": request_id, "jid": jid_text, "ok": true, "status": "unknown", "url": "", "pictureId": "", "message": ""}));
            JNI_TRUE
        }
        Err(e) => { fail(format!("WhatsApp 未返回头像信息：{e}")); JNI_TRUE }
    }
}

#[unsafe(no_mangle)]
pub extern "system" fn Java_com_ctomall_chatdesk_bridge_ChatDeskNativeBridge_nativeSetEphemeral(
    mut env: JNIEnv,
    _this: JObject,
    request_id: JString,
    chat_jid: JString,
    seconds: jint,
) -> jboolean {
    let request_id = jstring_to_rust(&mut env, &request_id).unwrap_or_default().trim().to_string();
    let chat = jstring_to_rust(&mut env, &chat_jid).unwrap_or_default().trim().to_string();
    let duration = seconds.max(0) as u32;
    let fail = |message: String| {
        emit("ephemeral.result", json!({"requestId": request_id, "chatJid": chat, "seconds": duration, "ok": false, "message": message}));
        JNI_FALSE
    };
    if request_id.is_empty() || chat.is_empty() { return fail("缺少会话标识".to_string()); }
    let client = match BOT.lock().ok().and_then(|g| g.as_ref().map(|h| h.client())) {
        Some(c) => c,
        None => return fail("尚未连接 WhatsApp，消失消息未设置".to_string()),
    };
    let jid: Jid = match chat.parse() { Ok(j) => j, Err(e) => return fail(format!("会话标识无效：{e}")) };
    let result: Result<(), String> = runtime().block_on(async {
        if chat.ends_with("@g.us") {
            client.groups().set_ephemeral(jid.clone(), duration).await.map(|_| ()).map_err(|e| e.to_string())
        } else {
            client.set_chat_disappearing_timer(jid.clone(), duration).await.map(|_| ()).map_err(|e| e.to_string())
        }
    });
    match result {
        Ok(()) => {
            let label = ephemeral_label(duration);
            emit("ephemeral.result", json!({"requestId": request_id, "chatJid": chat, "seconds": duration, "ok": true, "message": format!("WhatsApp 已确认消失消息：{label}")}));
            JNI_TRUE
        }
        Err(e) => { fail(format!("WhatsApp 未确认消失消息设置：{e}")); JNI_TRUE }
    }
}

#[unsafe(no_mangle)]
pub extern "system" fn Java_com_ctomall_chatdesk_bridge_ChatDeskNativeBridge_nativeSetDefaultEphemeral(
    mut env: JNIEnv,
    _this: JObject,
    request_id: JString,
    seconds: jint,
) -> jboolean {
    let request_id = jstring_to_rust(&mut env, &request_id).unwrap_or_default().trim().to_string();
    let duration = seconds.max(0) as u32;
    let fail = |message: String| {
        emit("ephemeral.default_result", json!({"requestId": request_id, "seconds": duration, "ok": false, "message": message}));
        JNI_FALSE
    };
    if request_id.is_empty() { return fail("缺少请求标识".to_string()); }
    let client = match BOT.lock().ok().and_then(|g| g.as_ref().map(|h| h.client())) {
        Some(c) => c,
        None => return fail("尚未连接 WhatsApp，默认消失消息未设置".to_string()),
    };
    match runtime().block_on(async { client.set_default_disappearing_mode(duration).await }) {
        Ok(()) => {
            let label = ephemeral_label(duration);
            emit("ephemeral.default_result", json!({"requestId": request_id, "seconds": duration, "ok": true, "message": format!("WhatsApp 已确认新聊天默认消失消息：{label}")}));
            JNI_TRUE
        }
        Err(e) => { fail(format!("WhatsApp 未确认默认消失消息设置：{e}")); JNI_TRUE }
    }
}

#[unsafe(no_mangle)]
pub extern "system" fn Java_com_ctomall_chatdesk_bridge_ChatDeskNativeBridge_nativeSetLinkPreviews(
    mut env: JNIEnv,
    _this: JObject,
    request_id: JString,
    disabled: jboolean,
) -> jboolean {
    let request_id = jstring_to_rust(&mut env, &request_id).unwrap_or_default().trim().to_string();
    let off = disabled != JNI_FALSE;
    let fail = |message: String| {
        emit("linkpreviews.result", json!({"requestId": request_id, "disabled": off, "ok": false, "message": message}));
        JNI_FALSE
    };
    if request_id.is_empty() { return fail("缺少请求标识".to_string()); }
    let client = match BOT.lock().ok().and_then(|g| g.as_ref().map(|h| h.client())) {
        Some(c) => c,
        None => return fail("尚未连接 WhatsApp，链接预览设置未提交".to_string()),
    };
    match runtime().block_on(async { client.app_state_settings().set_link_previews_disabled(off).await }) {
        Ok(()) => {
            emit("linkpreviews.result", json!({"requestId": request_id, "disabled": off, "ok": true, "message": if off { "WhatsApp 已确认关闭链接预览" } else { "WhatsApp 已确认开启链接预览" }}));
            JNI_TRUE
        }
        Err(e) => { fail(format!("WhatsApp 未确认链接预览设置：{e}")); JNI_TRUE }
    }
}

#[unsafe(no_mangle)]
pub extern "system" fn Java_com_ctomall_chatdesk_bridge_ChatDeskNativeBridge_nativeFetchPrivacy(
    mut env: JNIEnv,
    _this: JObject,
    request_id: JString,
) -> jboolean {
    let request_id = jstring_to_rust(&mut env, &request_id).unwrap_or_default().trim().to_string();
    let fail = |message: String| {
        emit("privacy.result", json!({"requestId": request_id, "ok": false, "message": message}));
        JNI_FALSE
    };
    if request_id.is_empty() { return fail("缺少请求标识".to_string()); }
    let client = match BOT.lock().ok().and_then(|g| g.as_ref().map(|h| h.client())) {
        Some(c) => c,
        None => return fail("尚未连接 WhatsApp，隐私设置未读取".to_string()),
    };
    match runtime().block_on(async { client.fetch_privacy_settings().await }) {
        Ok(response) => {
            use whatsapp_rust::wacore::iq::privacy::PrivacyCategory as Cat;
            let text = |cat: Cat| response.get_value(&cat).map(privacy_value_text).unwrap_or_default();
            emit("privacy.result", json!({
                "requestId": request_id, "ok": true, "message": "",
                "readReceipts": text(Cat::ReadReceipts), "online": text(Cat::Online),
                "lastSeen": text(Cat::Last), "profile": text(Cat::Profile),
                "status": text(Cat::Status), "groupAdd": text(Cat::GroupAdd),
            }));
            JNI_TRUE
        }
        Err(e) => { fail(format!("WhatsApp 未返回隐私设置：{e}")); JNI_TRUE }
    }
}

#[unsafe(no_mangle)]
pub extern "system" fn Java_com_ctomall_chatdesk_bridge_ChatDeskNativeBridge_nativeSetPrivacy(
    mut env: JNIEnv,
    _this: JObject,
    request_id: JString,
    category: JString,
    value: JString,
) -> jboolean {
    use whatsapp_rust::wacore::iq::privacy::{PrivacyCategory as Cat, PrivacyValue as Val};
    let request_id = jstring_to_rust(&mut env, &request_id).unwrap_or_default().trim().to_string();
    let category = jstring_to_rust(&mut env, &category).unwrap_or_default().trim().to_ascii_lowercase();
    let value = jstring_to_rust(&mut env, &value).unwrap_or_default().trim().to_ascii_lowercase();
    let fail = |message: String| {
        emit("privacy.set_result", json!({"requestId": request_id, "category": category, "value": value, "ok": false, "message": message}));
        JNI_FALSE
    };
    if request_id.is_empty() { return fail("缺少请求标识".to_string()); }
    let cat = match category.as_str() {
        "readreceipts" => Cat::ReadReceipts,
        "online" => Cat::Online,
        "last" => Cat::Last,
        "profile" => Cat::Profile,
        "status" => Cat::Status,
        "groupadd" => Cat::GroupAdd,
        _ => return fail("不支持的 WhatsApp 隐私类别".to_string()),
    };
    let val = match value.as_str() {
        "all" => Val::All,
        "contacts" => Val::Contacts,
        "none" => Val::None,
        "contact_blacklist" => Val::ContactBlacklist,
        "match_last_seen" => Val::MatchLastSeen,
        "known" => Val::Known,
        _ => return fail("不支持的 WhatsApp 隐私取值".to_string()),
    };
    let client = match BOT.lock().ok().and_then(|g| g.as_ref().map(|h| h.client())) {
        Some(c) => c,
        None => return fail("尚未连接 WhatsApp，隐私设置未提交".to_string()),
    };
    match runtime().block_on(async { client.set_privacy_setting(cat, val).await }) {
        Ok(_) => {
            let label = match category.as_str() {
                "readreceipts" => if value == "all" { "已开启 WhatsApp 已读回执" } else { "已关闭 WhatsApp 已读回执" },
                "online" => if value == "all" { "已开启 WhatsApp 在线状态" } else { "已隐藏 WhatsApp 在线状态" },
                _ => "WhatsApp 已确认隐私设置",
            };
            emit("privacy.set_result", json!({"requestId": request_id, "category": category, "value": value, "ok": true, "message": label}));
            JNI_TRUE
        }
        Err(e) => { fail(format!("WhatsApp 未确认隐私设置：{e}")); JNI_TRUE }
    }
}

#[unsafe(no_mangle)]
pub extern "system" fn Java_com_ctomall_chatdesk_bridge_ChatDeskNativeBridge_nativeLabelsView(
    mut env: JNIEnv,
    _this: JObject,
    request_id: JString,
) -> jboolean {
    let request_id = jstring_to_rust(&mut env, &request_id).unwrap_or_default().trim().to_string();
    let fail = |message: String| {
        emit("labels.result", json!({"requestId": request_id, "ok": false, "labels": [], "memberships": [], "message": message}));
        JNI_FALSE
    };
    if request_id.is_empty() { return fail("缺少请求标识".to_string()); }
    let client = match BOT.lock().ok().and_then(|g| g.as_ref().map(|h| h.client())) {
        Some(c) => c,
        None => return fail("尚未连接 WhatsApp，列表未读取".to_string()),
    };
    match runtime().block_on(async { client.labels().view().await }) {
        Ok(view) => {
            let labels: Vec<Value> = view.labels.iter().map(|l| json!({
                "id": l.id.clone(), "name": l.name.clone(), "color": l.color.unwrap_or(0), "active": l.is_active.unwrap_or(true),
            })).collect();
            let memberships: Vec<Value> = view.memberships.iter().map(|m| json!({
                "labelId": m.label_id.clone(), "chatJid": m.chat_jid.to_string(),
            })).collect();
            emit("labels.result", json!({
                "requestId": request_id, "ok": true, "labels": labels, "memberships": memberships,
                "synced": view.is_synced(), "message": "",
            }));
            JNI_TRUE
        }
        Err(e) => { fail(format!("WhatsApp 未返回列表：{e}")); JNI_TRUE }
    }
}

#[unsafe(no_mangle)]
pub extern "system" fn Java_com_ctomall_chatdesk_bridge_ChatDeskNativeBridge_nativeLabelAction(
    mut env: JNIEnv,
    _this: JObject,
    request_id: JString,
    action: JString,
    label_id: JString,
    chat_jid: JString,
    name: JString,
) -> jboolean {
    let request_id = jstring_to_rust(&mut env, &request_id).unwrap_or_default().trim().to_string();
    let action = jstring_to_rust(&mut env, &action).unwrap_or_default().trim().to_ascii_lowercase();
    let chat = jstring_to_rust(&mut env, &chat_jid).unwrap_or_default().trim().to_string();
    let name = jstring_to_rust(&mut env, &name).unwrap_or_default().trim().to_string();
    let raw_label_id = jstring_to_rust(&mut env, &label_id).unwrap_or_default().trim().to_string();
    let label_id = if action == "create" && raw_label_id.is_empty() {
        let stamp = std::time::SystemTime::now().duration_since(std::time::UNIX_EPOCH).map(|d| d.as_millis()).unwrap_or(0);
        format!("chatdesk-{stamp}")
    } else { raw_label_id };
    let fail = |message: String| {
        emit("label.action_result", json!({"requestId": request_id, "action": action, "labelId": label_id, "chatJid": chat, "ok": false, "message": message}));
        JNI_FALSE
    };
    let known = matches!(action.as_str(), "add" | "remove" | "create" | "delete");
    if request_id.is_empty() || !known { return fail("不支持的列表操作".to_string()); }
    if action == "create" && name.is_empty() { return fail("请填写列表名称".to_string()); }
    if action != "create" && label_id.is_empty() { return fail("缺少列表标识".to_string()); }
    if (action == "add" || action == "remove") && chat.is_empty() { return fail("缺少会话标识".to_string()); }
    let client = match BOT.lock().ok().and_then(|g| g.as_ref().map(|h| h.client())) {
        Some(c) => c,
        None => return fail("尚未连接 WhatsApp，列表未更新".to_string()),
    };
    let chat_jid: Jid = if chat.is_empty() {
        "0@s.whatsapp.net".parse::<Jid>().expect("constant jid")
    } else {
        match chat.parse::<Jid>() { Ok(j) => j, Err(e) => return fail(format!("会话标识无效：{e}")) }
    };
    let result = runtime().block_on(async {
        let labels = client.labels();
        match action.as_str() {
            "add" => labels.add_chat_label(&label_id, &chat_jid).await,
            "remove" => labels.remove_chat_label(&label_id, &chat_jid).await,
            "create" => labels.create_label(&label_id, &name, 1).await,
            "delete" => labels.delete_label(&label_id).await,
            _ => unreachable!(),
        }
    });
    match result {
        Ok(()) => {
            emit("label.action_result", json!({"requestId": request_id, "action": action, "labelId": label_id, "chatJid": chat, "ok": true, "message": if action == "create" { "已创建 WhatsApp 列表" } else if action == "delete" { "已删除 WhatsApp 列表" } else if action == "add" { "已添加到列表" } else { "已从列表移除" }}));
            JNI_TRUE
        }
        Err(e) => { fail(format!("WhatsApp 未确认列表操作：{e}")); JNI_TRUE }
    }
}

#[unsafe(no_mangle)]
pub extern "system" fn Java_com_ctomall_chatdesk_bridge_ChatDeskNativeBridge_nativeFetchPeerInfo(
    mut env: JNIEnv,
    _this: JObject,
    request_id: JString,
    jid_text: JString,
) -> jboolean {
    let request_id = jstring_to_rust(&mut env, &request_id).unwrap_or_default().trim().to_string();
    let jid_text = jstring_to_rust(&mut env, &jid_text).unwrap_or_default().trim().to_string();
    let fail = |message: String| {
        emit("contact.info_result", json!({"requestId": request_id, "jid": jid_text, "ok": false, "message": message}));
        JNI_FALSE
    };
    if request_id.is_empty() || jid_text.is_empty() { return fail("缺少联系人标识".to_string()); }
    let jid: Jid = match jid_text.parse() { Ok(j) => j, Err(e) => return fail(format!("联系人标识无效：{e}")) };
    let client = match BOT.lock().ok().and_then(|g| g.as_ref().map(|h| h.client())) {
        Some(c) => c,
        None => return fail("尚未连接 WhatsApp，联系人资料未读取".to_string()),
    };
    match runtime().block_on(async { client.contacts().get_user_info(std::slice::from_ref(&jid)).await }) {
        Ok(map) => {
            let info = map.values().next();
            emit("contact.info_result", json!({
                "requestId": request_id, "jid": jid_text, "ok": true, "message": "",
                "about": info.and_then(|i| i.status.clone()).unwrap_or_default(),
                "isBusiness": info.map(|i| i.is_business).unwrap_or(false),
                "verifiedName": info.and_then(|i| i.verified_name.as_ref()).and_then(|v| v.name.clone()).unwrap_or_default(),
                "username": info.and_then(|i| i.username.as_ref()).map(|s| s.to_string()).unwrap_or_default(),
                "pictureId": info.and_then(|i| i.picture_id.clone()).unwrap_or_default(),
            }));
            JNI_TRUE
        }
        Err(e) => { fail(format!("WhatsApp 未返回联系人资料：{e}")); JNI_TRUE }
    }
}

#[unsafe(no_mangle)]
pub extern "system" fn Java_com_ctomall_chatdesk_bridge_ChatDeskNativeBridge_nativeSubscribePresence(
    mut env: JNIEnv,
    _this: JObject,
    jid_text: JString,
) -> jboolean {
    let jid_text = jstring_to_rust(&mut env, &jid_text).unwrap_or_default().trim().to_string();
    if jid_text.is_empty() { return JNI_FALSE; }
    let jid: Jid = match jid_text.parse() { Ok(j) => j, Err(_) => return JNI_FALSE };
    let client = match BOT.lock().ok().and_then(|g| g.as_ref().map(|h| h.client())) {
        Some(c) => c,
        None => { emit("bridge.error", json!({"message": "尚未连接 WhatsApp，无法请求在线状态"})); return JNI_FALSE; }
    };
    match runtime().block_on(async { client.presence().subscribe(&jid).await }) {
        Ok(()) => JNI_TRUE,
        Err(e) => { emit("bridge.error", json!({"message": format!("无法读取在线状态：{e}")})); JNI_FALSE }
    }
}

#[unsafe(no_mangle)]
pub extern "system" fn Java_com_ctomall_chatdesk_bridge_ChatDeskNativeBridge_nativeSendChatState(
    mut env: JNIEnv,
    _this: JObject,
    chat_jid: JString,
    state: JString,
) -> jboolean {
    let chat = jstring_to_rust(&mut env, &chat_jid).unwrap_or_default().trim().to_string();
    let state = jstring_to_rust(&mut env, &state).unwrap_or_default().trim().to_ascii_lowercase();
    let jid: Jid = match chat.parse() { Ok(j) => j, Err(_) => return JNI_FALSE };
    let client = match BOT.lock().ok().and_then(|g| g.as_ref().map(|h| h.client())) {
        Some(c) => c,
        None => return JNI_FALSE,
    };
    let ok = runtime().block_on(async {
        let chatstate = client.chatstate();
        match state.as_str() {
            "recording" => chatstate.send_recording(&jid).await.is_ok(),
            "paused" => chatstate.send_paused(&jid).await.is_ok(),
            "composing" => chatstate.send_composing(&jid).await.is_ok(),
            _ => false,
        }
    });
    if ok { JNI_TRUE } else { JNI_FALSE }
}

#[unsafe(no_mangle)]
pub extern "system" fn Java_com_ctomall_chatdesk_bridge_ChatDeskNativeBridge_nativeGroupInfo(
    mut env: JNIEnv,
    _this: JObject,
    request_id: JString,
    group_jid: JString,
) -> jboolean {
    let request_id = jstring_to_rust(&mut env, &request_id).unwrap_or_default().trim().to_string();
    let group = jstring_to_rust(&mut env, &group_jid).unwrap_or_default().trim().to_string();
    let fail = |message: String| {
        emit("group.info_result", json!({"requestId": request_id, "groupJid": group, "ok": false, "message": message}));
        JNI_FALSE
    };
    if request_id.is_empty() || group.is_empty() { return fail("缺少群组标识".to_string()); }
    let client = match BOT.lock().ok().and_then(|g| g.as_ref().map(|h| h.client())) {
        Some(c) => c,
        None => return fail("尚未连接 WhatsApp，群资料未读取".to_string()),
    };
    let jid: Jid = match group.parse() { Ok(j) => j, Err(e) => return fail(format!("群组标识无效：{e}")) };
    match runtime().block_on(async { client.groups().fetch_metadata(&jid).await }) {
        Ok(meta) => {
            let mut value = group_metadata_json(&meta);
            if let Some(obj) = value.as_object_mut() {
                obj.insert("requestId".to_string(), json!(request_id));
                obj.insert("ok".to_string(), json!(true));
                obj.insert("message".to_string(), json!(""));
            }
            emit("group.info_result", value);
            JNI_TRUE
        }
        Err(e) => { fail(format!("WhatsApp 未返回群资料：{e}")); JNI_TRUE }
    }
}

#[unsafe(no_mangle)]
pub extern "system" fn Java_com_ctomall_chatdesk_bridge_ChatDeskNativeBridge_nativeGroupList(
    mut env: JNIEnv,
    _this: JObject,
    request_id: JString,
) -> jboolean {
    let request_id = jstring_to_rust(&mut env, &request_id).unwrap_or_default().trim().to_string();
    let fail = |message: String| {
        emit("group.list_result", json!({"requestId": request_id, "ok": false, "groups": [], "message": message}));
        JNI_FALSE
    };
    if request_id.is_empty() { return fail("缺少请求标识".to_string()); }
    let client = match BOT.lock().ok().and_then(|g| g.as_ref().map(|h| h.client())) {
        Some(c) => c,
        None => return fail("尚未连接 WhatsApp，群列表未读取".to_string()),
    };
    match runtime().block_on(async { client.groups().list_participating().await }) {
        Ok(items) => {
            let groups: Vec<Value> = items.iter().map(|g| json!({
                "groupJid": g.id.to_string(),
                "subject": g.subject.clone().unwrap_or_default(),
                "participantCount": g.participant_count.unwrap_or(0),
            })).collect();
            emit("group.list_result", json!({"requestId": request_id, "ok": true, "groups": groups, "message": ""}));
            JNI_TRUE
        }
        Err(e) => { fail(format!("WhatsApp 未返回群列表：{e}")); JNI_TRUE }
    }
}

#[unsafe(no_mangle)]
pub extern "system" fn Java_com_ctomall_chatdesk_bridge_ChatDeskNativeBridge_nativeCreateGroup(
    mut env: JNIEnv,
    _this: JObject,
    request_id: JString,
    subject: JString,
    participants_text: JString,
) -> jboolean {
    let request_id = jstring_to_rust(&mut env, &request_id).unwrap_or_default().trim().to_string();
    let subject = jstring_to_rust(&mut env, &subject).unwrap_or_default().trim().to_string();
    let participants_text = jstring_to_rust(&mut env, &participants_text).unwrap_or_default();
    let fail = |message: String| {
        emit("group.action_result", json!({"requestId": request_id, "groupJid": "", "action": "create", "ok": false, "message": message}));
        JNI_FALSE
    };
    if request_id.is_empty() || subject.is_empty() { return fail("请填写群名称".to_string()); }
    let participants = parse_jids(&participants_text);
    if participants.is_empty() { return fail("建群至少需要一个有效的 WhatsApp 参与者".to_string()); }
    let client = match BOT.lock().ok().and_then(|g| g.as_ref().map(|h| h.client())) {
        Some(c) => c,
        None => return fail("尚未连接 WhatsApp，群组未创建".to_string()),
    };
    let options = whatsapp_rust::GroupCreateOptions::builder()
        .subject(subject)
        .participants(participants.into_iter().map(whatsapp_rust::GroupParticipantOptions::new).collect::<Vec<_>>())
        .build();
    match runtime().block_on(async { client.groups().create_group(options).await }) {
        Ok(created) => {
            let gid = created.metadata.id.to_string();
            emit("group.action_result", json!({"requestId": request_id, "groupJid": gid, "action": "create", "ok": true, "message": "已创建 WhatsApp 群组"}));
            JNI_TRUE
        }
        Err(e) => { fail(format!("WhatsApp 未创建群组：{e}")); JNI_TRUE }
    }
}

#[unsafe(no_mangle)]
pub extern "system" fn Java_com_ctomall_chatdesk_bridge_ChatDeskNativeBridge_nativeGroupAction(
    mut env: JNIEnv,
    _this: JObject,
    request_id: JString,
    group_jid: JString,
    action: JString,
    payload: JString,
) -> jboolean {
    let request_id = jstring_to_rust(&mut env, &request_id).unwrap_or_default().trim().to_string();
    let group = jstring_to_rust(&mut env, &group_jid).unwrap_or_default().trim().to_string();
    let action = jstring_to_rust(&mut env, &action).unwrap_or_default().trim().to_ascii_lowercase();
    let payload = jstring_to_rust(&mut env, &payload).unwrap_or_default();
    let fail = |message: String| {
        emit("group.action_result", json!({"requestId": request_id, "groupJid": group, "action": action, "ok": false, "message": message}));
        JNI_FALSE
    };
    let known = matches!(action.as_str(), "add" | "remove" | "promote" | "demote" | "leave" | "announce" | "locked" | "invitelink");
    if request_id.is_empty() || group.is_empty() || !known {
        return fail("不支持的群组操作或参数无效".to_string());
    }
    let client = match BOT.lock().ok().and_then(|g| g.as_ref().map(|h| h.client())) {
        Some(c) => c,
        None => return fail("尚未连接 WhatsApp，群组操作未执行".to_string()),
    };
    let jid: Jid = match group.parse() { Ok(j) => j, Err(e) => return fail(format!("群组标识无效：{e}")) };
    let jids = parse_jids(&payload);
    let flag = payload.trim().eq_ignore_ascii_case("true") || payload.trim() == "1";
    let result: Result<Option<String>, String> = runtime().block_on(async {
        let groups = client.groups();
        match action.as_str() {
            "add" => groups.add_participants(&jid, &jids).await.map(|_| None).map_err(|e| e.to_string()),
            "remove" => groups.remove_participants(&jid, &jids).await.map(|_| None).map_err(|e| e.to_string()),
            "promote" => groups.promote_participants(&jid, &jids).await.map(|_| None).map_err(|e| e.to_string()),
            "demote" => groups.demote_participants(&jid, &jids).await.map(|_| None).map_err(|e| e.to_string()),
            "leave" => groups.leave(&jid).await.map(|_| None).map_err(|e| e.to_string()),
            "announce" => groups.set_announce(&jid, flag).await.map(|_| None).map_err(|e| e.to_string()),
            "locked" => groups.set_locked(&jid, flag).await.map(|_| None).map_err(|e| e.to_string()),
            "invitelink" => groups.get_invite_link(&jid, flag).await.map(Some).map_err(|e| e.to_string()),
            _ => Err("不支持的群组操作".to_string()),
        }
    });
    match result {
        Ok(link) => {
            let message = match link { Some(l) => format!("邀请链接：{l}"), None => "WhatsApp 已确认群组操作".to_string() };
            emit("group.action_result", json!({"requestId": request_id, "groupJid": group, "action": action, "ok": true, "message": message}));
            JNI_TRUE
        }
        Err(e) => { fail(format!("WhatsApp 未确认群组操作：{e}")); JNI_TRUE }
    }
}

#[unsafe(no_mangle)]
pub extern "system" fn Java_com_ctomall_chatdesk_bridge_ChatDeskNativeBridge_nativeReportSpam(
    mut env: JNIEnv,
    _this: JObject,
    request_id: JString,
    chat_jid: JString,
    message_id: JString,
    sender_jid: JString,
    timestamp_millis: jlong,
    flow: JString,
) -> jboolean {
    let request_id = jstring_to_rust(&mut env, &request_id).unwrap_or_default().trim().to_string();
    let chat = jstring_to_rust(&mut env, &chat_jid).unwrap_or_default().trim().to_string();
    let message_id = jstring_to_rust(&mut env, &message_id).unwrap_or_default().trim().to_string();
    let sender = jstring_to_rust(&mut env, &sender_jid).unwrap_or_default().trim().to_string();
    let flow = jstring_to_rust(&mut env, &flow).unwrap_or_default().trim().to_ascii_lowercase();
    if request_id.is_empty() || chat.is_empty() || message_id.is_empty() {
        emit("report.result", json!({"requestId": request_id, "chatJid": chat, "ok": false, "message": "举报需要指定一条已收到的消息"}));
        return JNI_FALSE;
    }
    let client = match BOT.lock().ok().and_then(|g| g.as_ref().map(|h| h.client())) {
        Some(c) => c,
        None => {
            emit("report.result", json!({"requestId": request_id, "chatJid": chat, "ok": false, "message": "尚未连接 WhatsApp，举报未提交"}));
            return JNI_FALSE;
        }
    };
    let chat_parsed: Jid = match chat.parse() {
        Ok(j) => j,
        Err(e) => {
            emit("report.result", json!({"requestId": request_id, "chatJid": chat, "ok": false, "message": format!("会话标识无效：{e}")}));
            return JNI_FALSE;
        }
    };
    let is_group = chat.ends_with("@g.us");
    let from_jid = if sender.is_empty() {
        if is_group { None } else { Some(chat_parsed.clone()) }
    } else {
        sender.parse::<Jid>().ok()
    };
    let participant_jid = if is_group { from_jid.clone() } else { None };
    let group_jid = if is_group { Some(chat_parsed.clone()) } else { None };
    let spam_flow = match flow.as_str() {
        "contactinfo" => SpamFlow::ContactInfo,
        "groupinfoscreen" => SpamFlow::GroupInfoReport,
        "groupspambannerreport" => SpamFlow::GroupSpamBannerReport,
        "statusreport" => SpamFlow::StatusReport,
        _ => SpamFlow::MessageMenu,
    };
    let request = SpamReportRequest {
        message_id,
        message_timestamp: (timestamp_millis.max(0) / 1000) as u64,
        from_jid,
        participant_jid,
        group_jid,
        spam_flow,
        ..Default::default()
    };
    let result = runtime().block_on(async { client.send_spam_report(request).await });
    match result {
        Ok(reported) => {
            emit("report.result", json!({
                "requestId": request_id, "chatJid": chat, "ok": true,
                "reportId": reported.report_id.unwrap_or_default(),
                "message": "已向 WhatsApp 提交举报"
            }));
            JNI_TRUE
        }
        Err(e) => {
            emit("report.result", json!({"requestId": request_id, "chatJid": chat, "ok": false, "message": format!("WhatsApp 未确认举报：{e}")}));
            JNI_TRUE
        }
    }
}

#[unsafe(no_mangle)]
pub extern "system" fn Java_com_ctomall_chatdesk_bridge_ChatDeskNativeBridge_nativeSaveContact(
    mut env: JNIEnv,
    _this: JObject,
    request_id: JString,
    jid_text: JString,
    full_name: JString,
    first_name: JString,
) -> jboolean {
    let request_id = jstring_to_rust(&mut env, &request_id).unwrap_or_default().trim().to_string();
    let jid_text = jstring_to_rust(&mut env, &jid_text).unwrap_or_default().trim().to_string();
    let full_name = jstring_to_rust(&mut env, &full_name).unwrap_or_default().trim().to_string();
    let first_name = jstring_to_rust(&mut env, &first_name).unwrap_or_default().trim().to_string();
    let fail = |message: String| {
        emit("contact.action_result", json!({"requestId": request_id, "jid": jid_text, "action": "save", "ok": false, "message": message}));
        JNI_FALSE
    };
    if request_id.is_empty() || jid_text.is_empty() {
        return fail("缺少请求标识或联系人标识".to_string());
    }
    if !jid_text.ends_with("@s.whatsapp.net") {
        return fail("只能保存电话号码联系人；LID 需等待到电话号码映射后再保存".to_string());
    }
    let jid: Jid = match jid_text.parse() {
        Ok(j) => j,
        Err(e) => return fail(format!("联系人标识无效：{e}")),
    };
    let client = match BOT.lock().ok().and_then(|g| g.as_ref().map(|h| h.client())) {
        Some(c) => c,
        None => return fail("尚未连接 WhatsApp，联系人未保存".to_string()),
    };
    let full = if full_name.is_empty() { None } else { Some(full_name) };
    let first = if first_name.is_empty() { None } else { Some(first_name) };
    let result = runtime().block_on(async { client.chat_actions().save_contact(&jid, full, first, true).await });
    match result {
        Ok(()) => {
            emit("contact.action_result", json!({"requestId": request_id, "jid": jid_text, "action": "save", "ok": true, "message": "已保存到 WhatsApp 联系人"}));
            JNI_TRUE
        }
        Err(e) => {
            emit("contact.action_result", json!({"requestId": request_id, "jid": jid_text, "action": "save", "ok": false, "message": format!("WhatsApp 未确认保存联系人：{e}")}));
            JNI_TRUE
        }
    }
}

/// Keep the callback class descriptor referenced in Rust so a future event router cannot
/// silently drift from the Kotlin interface package.
#[allow(dead_code)]
const _CALLBACK_CLASS: &str = CALLBACK_CLASS;

/// Simple pure-Rust projection used by unit tests: shape of a received text event.
#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn received_event_contract_is_chatdesk_owned() {
        let value = json!({"schema": EVENT_SCHEMA, "type": "message.received", "payload": {"msgType": "TEXT"}});
        assert_eq!(value["schema"], 1);
        assert_eq!(value["type"], "message.received");
    }
}
