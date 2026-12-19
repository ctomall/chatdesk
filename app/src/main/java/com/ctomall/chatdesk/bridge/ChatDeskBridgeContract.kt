package com.ctomall.chatdesk.bridge

import org.json.JSONObject

/** Immutable UI-facing state derived only from ChatDesk's own bridge event envelope. */
data class ChatDeskBridgeSnapshot(
    val phase: String = "idle",
    val message: String = "",
    val qrCode: String? = null,
    val pairCode: String? = null,
    val ownJid: String = "",
    val connected: Boolean = false,
    val loggedIn: Boolean = false,
    val lastEventType: String = ""
)

/** Result of an explicitly requested single-number WhatsApp verification. Never derived from names. */
data class ChatDeskContactResolution(
    val requestId: String = "",
    val status: String = "",
    val phone: String = "",
    val jid: String = "",
    val altJid: String = "",
    val isBusiness: Boolean = false,
    val message: String = ""
)

data class ChatDeskPollOption(val name: String, val votes: Int)
data class ChatDeskGroupParticipant(val jid: String, val phone: String = "", val name: String = "", val role: String = "member")
data class ChatDeskGroupInfo(
    val groupJid: String, val subject: String = "", val description: String = "",
    val participants: List<ChatDeskGroupParticipant> = emptyList(), val participantCount: Int = 0,
    val locked: Boolean = false, val announcement: Boolean = false, val membershipApproval: Boolean = false
)
data class ChatDeskGroupSummary(val groupJid: String, val subject: String = "", val participantCount: Int = 0)
data class ChatDeskPeerInfo(
    val jid: String, val about: String = "", val isBusiness: Boolean = false,
    val verifiedName: String = "", val username: String = "", val pictureId: String = ""
)
data class ChatDeskPeerPresence(val jid: String, val status: String = "", val lastSeen: Long = 0L)
data class ChatDeskChatPresence(val chatJid: String, val senderJid: String = "", val state: String = "")
data class ChatDeskLabel(val id: String, val name: String, val color: Int = 0, val active: Boolean = true)
data class ChatDeskLabelMembership(val labelId: String, val chatJid: String)
data class ChatDeskWhatsAppPrivacy(
    val readReceipts: String = "", val online: String = "", val lastSeen: String = "",
    val profile: String = "", val status: String = "", val groupAdd: String = ""
)
data class ChatDeskStatusUpdate(
    val id: String, val senderJid: String, val senderName: String = "", val timestamp: Long = 0L,
    val text: String = "", val msgType: String = "TEXT", val durationSec: Int = 0
)

data class ChatDeskIncomingMessage(
    val id: String,
    val chatJid: String,
    val senderJid: String,
    val senderName: String,
    val fromMe: Boolean,
    val timestamp: Long,
    val text: String,
    val msgType: String,
    val ownJid: String,
    val chatAltJid: String = "",
    val durationSeconds: Int = 0,
    val fileName: String = "",
    val mimeType: String = "",
    val fileSize: Long = 0L,
    val locationName: String = "",
    val locationAddress: String = "",
    val latitude: Double = 0.0,
    val longitude: Double = 0.0,
    val contactName: String = "",
    val contactPhone: String = "",
    val pollQuestion: String = "",
    val pollOptions: List<String> = emptyList(),
    val pollSelectable: Int = 0,
    val quotedId: String = "",
    val quotedText: String = ""
)

sealed interface ChatDeskBridgeEvent {
    data class State(val phase: String, val message: String, val ownJid: String) : ChatDeskBridgeEvent
    data class Qr(val code: String, val timeoutSec: Long) : ChatDeskBridgeEvent
    data class PairCode(val code: String, val timeoutSec: Long) : ChatDeskBridgeEvent
    data class MessageReceived(val message: ChatDeskIncomingMessage) : ChatDeskBridgeEvent
    data class MessageSent(val id: String, val chatJid: String) : ChatDeskBridgeEvent
    data class Receipt(val ids: List<String>, val status: String, val chatJid: String, val timestamp: Long) : ChatDeskBridgeEvent
    data class Reaction(val targetMessageId: String, val emoji: String, val chatJid: String, val senderJid: String, val fromMe: Boolean, val timestamp: Long) : ChatDeskBridgeEvent
    data class Edited(val targetMessageId: String, val newText: String, val chatJid: String, val fromMe: Boolean) : ChatDeskBridgeEvent
    data class Revoked(val targetMessageId: String, val chatJid: String, val fromMe: Boolean) : ChatDeskBridgeEvent
    data class ChatHistory(
        val chatJid: String, val name: String, val archived: Boolean, val pinned: Int, val unreadCount: Int,
        val lastTimestamp: Long, val messages: List<ChatDeskIncomingMessage>
    ) : ChatDeskBridgeEvent
    data class HistoryProgress(val syncType: String, val progress: Int, val conversations: Int) : ChatDeskBridgeEvent
    data class ContactName(val jid: String, val name: String)
    data class ContactNames(val names: List<ContactName>) : ChatDeskBridgeEvent
    data class JidAlias(val jid: String, val altJid: String)
    data class IdentityMappings(val mappings: List<JidAlias>) : ChatDeskBridgeEvent
data class MediaDownloaded(val chatJid: String, val messageId: String, val localPath: String, val fileSize: Long) : ChatDeskBridgeEvent
data class ContactResolved(val resolution: ChatDeskContactResolution) : ChatDeskBridgeEvent
data class MediaFailed(val chatJid: String, val messageId: String, val kind: String, val reason: String, val message: String) : ChatDeskBridgeEvent
data class ChatActionResult(val requestId: String, val chatJid: String, val action: String, val ok: Boolean, val message: String) : ChatDeskBridgeEvent
data class BlockResult(val requestId: String, val chatJid: String, val action: String, val ok: Boolean, val message: String) : ChatDeskBridgeEvent
data class BlockState(val requestId: String, val chatJid: String, val blocked: Boolean, val ok: Boolean, val message: String) : ChatDeskBridgeEvent
data class PushNameResult(val requestId: String, val name: String, val ok: Boolean, val syncPending: Boolean, val message: String) : ChatDeskBridgeEvent
data class AboutResult(val requestId: String, val ok: Boolean, val cleared: Boolean, val message: String) : ChatDeskBridgeEvent
data class ChatLocked(val chatJid: String, val locked: Boolean) : ChatDeskBridgeEvent
data class ReportResult(val requestId: String, val chatJid: String, val ok: Boolean, val reportId: String, val message: String) : ChatDeskBridgeEvent
data class ContactActionResult(val requestId: String, val jid: String, val action: String, val ok: Boolean, val message: String) : ChatDeskBridgeEvent
data class PollUpdated(val chatJid: String, val messageId: String, val options: List<ChatDeskPollOption>, val myVotes: List<String>) : ChatDeskBridgeEvent
data class PollVoteResult(val requestId: String, val chatJid: String, val messageId: String, val ok: Boolean, val myVotes: List<String>, val message: String) : ChatDeskBridgeEvent
data class GroupInfoResult(val requestId: String, val groupJid: String, val ok: Boolean, val message: String, val group: ChatDeskGroupInfo?) : ChatDeskBridgeEvent
data class GroupListResult(val requestId: String, val ok: Boolean, val message: String, val groups: List<ChatDeskGroupSummary>) : ChatDeskBridgeEvent
data class GroupActionResult(val requestId: String, val groupJid: String, val action: String, val ok: Boolean, val message: String) : ChatDeskBridgeEvent
data class GroupChanged(val groupJid: String) : ChatDeskBridgeEvent
data class PeerInfoResult(val requestId: String, val jid: String, val ok: Boolean, val message: String, val info: ChatDeskPeerInfo?) : ChatDeskBridgeEvent
data class PeerPresence(val jid: String, val status: String, val lastSeen: Long) : ChatDeskBridgeEvent
data class ChatPresence(val chatJid: String, val senderJid: String, val state: String) : ChatDeskBridgeEvent
data class PeerAboutUpdated(val jid: String, val about: String) : ChatDeskBridgeEvent
data class PeerPictureChanged(val jid: String, val removed: Boolean, val pictureId: String) : ChatDeskBridgeEvent
data class LabelsResult(val requestId: String, val ok: Boolean, val message: String, val labels: List<ChatDeskLabel>, val memberships: List<ChatDeskLabelMembership>, val synced: Boolean = false) : ChatDeskBridgeEvent
data class LabelActionResult(val requestId: String, val action: String, val labelId: String, val chatJid: String, val ok: Boolean, val message: String) : ChatDeskBridgeEvent
data class LabelsChanged(val kind: String) : ChatDeskBridgeEvent
data class StarResult(val requestId: String, val chatJid: String, val messageId: String, val starred: Boolean, val ok: Boolean, val message: String) : ChatDeskBridgeEvent
data class StarUpdated(val chatJid: String, val messageId: String, val starred: Boolean, val fromMe: Boolean) : ChatDeskBridgeEvent
data class PrivacyResult(val requestId: String, val ok: Boolean, val message: String, val privacy: ChatDeskWhatsAppPrivacy?) : ChatDeskBridgeEvent
data class PrivacySetResult(val requestId: String, val category: String, val value: String, val ok: Boolean, val message: String) : ChatDeskBridgeEvent
data class EphemeralResult(val requestId: String, val chatJid: String, val seconds: Int, val ok: Boolean, val message: String) : ChatDeskBridgeEvent
data class EphemeralDefaultResult(val requestId: String, val seconds: Int, val ok: Boolean, val message: String) : ChatDeskBridgeEvent
data class LinkPreviewsResult(val requestId: String, val disabled: Boolean, val ok: Boolean, val message: String) : ChatDeskBridgeEvent
data class AvatarResult(val requestId: String, val jid: String, val ok: Boolean, val status: String, val url: String, val pictureId: String, val message: String) : ChatDeskBridgeEvent
data class StatusReceived(val status: ChatDeskStatusUpdate) : ChatDeskBridgeEvent
data class StatusViewResult(val requestId: String, val messageId: String, val ok: Boolean, val message: String) : ChatDeskBridgeEvent
data class StatusSent(val requestId: String, val id: String, val text: String, val ok: Boolean, val message: String) : ChatDeskBridgeEvent
data class Failure(val message: String) : ChatDeskBridgeEvent
}

/**
 * Parses ChatDesk's own envelope: {"schema":1,"type":"...","payload":{...}}.
 * The package/type names are ChatDesk-owned and intentionally unrelated to any other client.
 */
object ChatDeskEventEnvelope {
    const val SCHEMA = 1

    fun parse(eventType: String, envelopeJson: String): ChatDeskBridgeEvent {
        val root = JSONObject(envelopeJson)
        require(root.optInt("schema", 0) == SCHEMA) { "不支持的 ChatDesk 事件 schema" }
        val type = root.optString("type")
        require(type == eventType) { "事件 type 与回调参数不一致：$type / $eventType" }
        val p = root.optJSONObject("payload") ?: JSONObject()
        return when (type) {
            "bridge.state" -> ChatDeskBridgeEvent.State(
                p.optString("state", "idle"), p.optString("message"), p.optString("ownJid")
            )
            "pairing.qr" -> ChatDeskBridgeEvent.Qr(p.optString("code"), p.optLong("timeoutSec", 0L))
            "pairing.code" -> ChatDeskBridgeEvent.PairCode(p.optString("code"), p.optLong("timeoutSec", 0L))
            "message.received" -> ChatDeskBridgeEvent.MessageReceived(
                ChatDeskIncomingMessage(
                    id = p.optString("id"), chatJid = p.optString("chatJid"), senderJid = p.optString("senderJid"),
                    senderName = p.optString("senderName"), fromMe = p.optBoolean("fromMe", false),
                    timestamp = p.optLong("timestamp", 0L), text = p.optString("text"),
                    msgType = p.optString("msgType", "TEXT").ifBlank { "TEXT" }, ownJid = p.optString("ownJid"),
                    chatAltJid = p.optString("chatAltJid"), durationSeconds = p.optInt("durationSec", 0),
                    fileName = p.optString("fileName"), mimeType = p.optString("mimeType"), fileSize = p.optLong("fileSize", 0L),
                    locationName = p.optString("locationName"), locationAddress = p.optString("locationAddress"),
                    latitude = p.optDouble("latitude", 0.0), longitude = p.optDouble("longitude", 0.0),
                    contactName = p.optString("contactName"), contactPhone = p.optString("contactPhone"),
                    pollQuestion = p.optString("pollQuestion"),
                    pollOptions = p.optJSONArray("pollOptions")?.let { arr -> (0 until arr.length()).map { arr.optString(it) }.filter { it.isNotBlank() } }.orEmpty(),
                    pollSelectable = p.optInt("pollSelectable", 0),
                    quotedId = p.optString("quotedId"), quotedText = p.optString("quotedText")
                )
            )
            "message.sent" -> ChatDeskBridgeEvent.MessageSent(p.optString("id"), p.optString("chatJid"))
            "message.receipt" -> {
                val ids = p.optJSONArray("ids")?.let { arr -> (0 until arr.length()).map { arr.optString(it) }.filter { it.isNotBlank() } }.orEmpty()
                ChatDeskBridgeEvent.Receipt(ids, p.optString("status").uppercase(), p.optString("chatJid"), p.optLong("timestamp", 0L))
            }
            "message.reaction" -> ChatDeskBridgeEvent.Reaction(
                p.optString("targetMessageId"), p.optString("emoji"), p.optString("chatJid"),
                p.optString("senderJid"), p.optBoolean("fromMe", false), p.optLong("timestamp", 0L)
            )
            "message.edited" -> ChatDeskBridgeEvent.Edited(
                p.optString("targetMessageId"), p.optString("newText"), p.optString("chatJid"), p.optBoolean("fromMe", false)
            )
            "message.revoked" -> ChatDeskBridgeEvent.Revoked(
                p.optString("targetMessageId"), p.optString("chatJid"), p.optBoolean("fromMe", false)
            )
            "chat.history" -> {
                val messages = p.optJSONArray("messages")?.let { arr ->
                    (0 until arr.length()).mapNotNull { i ->
                        val m = arr.optJSONObject(i) ?: return@mapNotNull null
                        ChatDeskIncomingMessage(
                            id = m.optString("id"), chatJid = m.optString("chatJid").ifBlank { p.optString("chatJid") },
                            senderJid = m.optString("senderJid"), senderName = m.optString("senderName"),
                            fromMe = m.optBoolean("fromMe", false), timestamp = m.optLong("timestamp", 0L),
                            text = m.optString("text"), msgType = m.optString("msgType", "TEXT").ifBlank { "TEXT" },
                            ownJid = m.optString("ownJid"), durationSeconds = m.optInt("durationSec", 0),
                            fileName = m.optString("fileName"), mimeType = m.optString("mimeType"), fileSize = m.optLong("fileSize", 0L),
                            locationName = m.optString("locationName"), locationAddress = m.optString("locationAddress"),
                            latitude = m.optDouble("latitude", 0.0), longitude = m.optDouble("longitude", 0.0),
                            contactName = m.optString("contactName"), contactPhone = m.optString("contactPhone"),
                            pollQuestion = m.optString("pollQuestion"),
                            pollOptions = m.optJSONArray("pollOptions")?.let { arr -> (0 until arr.length()).map { arr.optString(it) }.filter { it.isNotBlank() } }.orEmpty(),
                            pollSelectable = m.optInt("pollSelectable", 0),
                            quotedId = m.optString("quotedId"), quotedText = m.optString("quotedText")
                        )
                    }
                }.orEmpty()
                ChatDeskBridgeEvent.ChatHistory(
                    p.optString("chatJid"), p.optString("name"), p.optBoolean("archived", false),
                    p.optInt("pinned", 0), p.optInt("unreadCount", 0), p.optLong("lastTimestamp", 0L), messages
                )
            }
            "history.progress" -> ChatDeskBridgeEvent.HistoryProgress(
                p.optString("syncType"), p.optInt("progress", 0), p.optInt("conversations", 0)
            )
            "contacts.names" -> {
                val arr = p.optJSONArray("names")
                val names = (0 until (arr?.length() ?: 0)).mapNotNull { i ->
                    val n = arr?.optJSONObject(i) ?: return@mapNotNull null
                    val jid = n.optString("jid").trim()
                    val name = n.optString("name").trim()
                    if (jid.isEmpty() || name.isEmpty()) null else ChatDeskBridgeEvent.ContactName(jid, name)
                }
                ChatDeskBridgeEvent.ContactNames(names)
            }
            "identity.mappings" -> {
                val arr = p.optJSONArray("mappings")
                val mappings = (0 until (arr?.length() ?: 0)).mapNotNull { i ->
                    val m = arr?.optJSONObject(i) ?: return@mapNotNull null
                    val jid = m.optString("jid").trim()
                    val altJid = m.optString("altJid").trim()
                    if (jid.isEmpty() || altJid.isEmpty() || jid == altJid) null else ChatDeskBridgeEvent.JidAlias(jid, altJid)
                }
                ChatDeskBridgeEvent.IdentityMappings(mappings)
            }
"media.downloaded" -> ChatDeskBridgeEvent.MediaDownloaded(
p.optString("chatJid"), p.optString("messageId"), p.optString("localPath"), p.optLong("fileSize", 0L)
)
"contact.resolved" -> ChatDeskBridgeEvent.ContactResolved(
ChatDeskContactResolution(
requestId = p.optString("requestId"), status = p.optString("status"), phone = p.optString("phone"),
jid = p.optString("jid"), altJid = p.optString("altJid"), isBusiness = p.optBoolean("isBusiness", false),
message = p.optString("message")
)
)
"media.failed" -> ChatDeskBridgeEvent.MediaFailed(
p.optString("chatJid"), p.optString("messageId"), p.optString("kind"), p.optString("reason"), p.optString("message")
)
"chat.action_result" -> ChatDeskBridgeEvent.ChatActionResult(
p.optString("requestId"), p.optString("chatJid"), p.optString("action"), p.optBoolean("ok", false), p.optString("message")
)
"contact.block_result" -> ChatDeskBridgeEvent.BlockResult(
p.optString("requestId"), p.optString("chatJid"), p.optString("action"), p.optBoolean("ok", false), p.optString("message")
)
"contact.block_state" -> ChatDeskBridgeEvent.BlockState(
p.optString("requestId"), p.optString("chatJid"), p.optBoolean("blocked", false), p.optBoolean("ok", false), p.optString("message")
)
"profile.push_name_result" -> ChatDeskBridgeEvent.PushNameResult(
p.optString("requestId"), p.optString("name"), p.optBoolean("ok", false), p.optBoolean("syncPending", false), p.optString("message")
)
            "profile.about_result" -> ChatDeskBridgeEvent.AboutResult(
p.optString("requestId"), p.optBoolean("ok", false), p.optBoolean("cleared", false), p.optString("message")
)
            "chat.lock_updated" -> ChatDeskBridgeEvent.ChatLocked(p.optString("chatJid"), p.optBoolean("locked", false))
            "report.result" -> ChatDeskBridgeEvent.ReportResult(
                p.optString("requestId"), p.optString("chatJid"), p.optBoolean("ok", false),
                p.optString("reportId"), p.optString("message")
            )
            "contact.action_result" -> ChatDeskBridgeEvent.ContactActionResult(
                p.optString("requestId"), p.optString("jid"), p.optString("action"),
                p.optBoolean("ok", false), p.optString("message")
            )
            "poll.updated" -> {
                val arr = p.optJSONArray("options")
                val options = (0 until (arr?.length() ?: 0)).mapNotNull { i ->
                    val o = arr?.optJSONObject(i) ?: return@mapNotNull null
                    ChatDeskPollOption(o.optString("name"), o.optInt("votes", 0))
                }
                val votes = p.optJSONArray("myVotes")
                ChatDeskBridgeEvent.PollUpdated(
                    p.optString("chatJid"), p.optString("messageId"), options,
                    (0 until (votes?.length() ?: 0)).map { votes?.optString(it).orEmpty() }.filter { it.isNotBlank() }
                )
            }
            "poll.vote_result" -> {
                val votes = p.optJSONArray("myVotes")
                ChatDeskBridgeEvent.PollVoteResult(
                    p.optString("requestId"), p.optString("chatJid"), p.optString("messageId"),
                    p.optBoolean("ok", false),
                    (0 until (votes?.length() ?: 0)).map { votes?.optString(it).orEmpty() }.filter { it.isNotBlank() },
                    p.optString("message")
                )
            }
            "group.info_result" -> {
                val ok = p.optBoolean("ok", false)
                val arr = p.optJSONArray("participants")
                val participants = (0 until (arr?.length() ?: 0)).mapNotNull { i ->
                    val o = arr?.optJSONObject(i) ?: return@mapNotNull null
                    ChatDeskGroupParticipant(o.optString("jid"), o.optString("phone"), o.optString("name"), o.optString("role", "member"))
                }
                val info = if (ok) ChatDeskGroupInfo(
                    p.optString("groupJid"), p.optString("subject"), p.optString("description"), participants,
                    p.optInt("participantCount", participants.size), p.optBoolean("locked", false),
                    p.optBoolean("announcement", false), p.optBoolean("membershipApproval", false)
                ) else null
                ChatDeskBridgeEvent.GroupInfoResult(p.optString("requestId"), p.optString("groupJid"), ok, p.optString("message"), info)
            }
            "group.list_result" -> {
                val arr = p.optJSONArray("groups")
                val groups = (0 until (arr?.length() ?: 0)).mapNotNull { i ->
                    val o = arr?.optJSONObject(i) ?: return@mapNotNull null
                    ChatDeskGroupSummary(o.optString("groupJid"), o.optString("subject"), o.optInt("participantCount", 0))
                }
                ChatDeskBridgeEvent.GroupListResult(p.optString("requestId"), p.optBoolean("ok", false), p.optString("message"), groups)
            }
            "group.action_result" -> ChatDeskBridgeEvent.GroupActionResult(
                p.optString("requestId"), p.optString("groupJid"), p.optString("action"),
                p.optBoolean("ok", false), p.optString("message")
            )
            "group.changed" -> ChatDeskBridgeEvent.GroupChanged(p.optString("groupJid"))
            "contact.info_result" -> ChatDeskBridgeEvent.PeerInfoResult(
                p.optString("requestId"), p.optString("jid"), p.optBoolean("ok", false), p.optString("message"),
                if (p.optBoolean("ok", false)) ChatDeskPeerInfo(
                    p.optString("jid"), p.optString("about"), p.optBoolean("isBusiness", false),
                    p.optString("verifiedName"), p.optString("username"), p.optString("pictureId")
                ) else null
            )
            "contact.presence" -> ChatDeskBridgeEvent.PeerPresence(p.optString("jid"), p.optString("status"), p.optLong("lastSeen", 0L))
            "chat.presence" -> ChatDeskBridgeEvent.ChatPresence(p.optString("chatJid"), p.optString("senderJid"), p.optString("state"))
            "contact.about_updated" -> ChatDeskBridgeEvent.PeerAboutUpdated(p.optString("jid"), p.optString("about"))
            "contact.picture_changed" -> ChatDeskBridgeEvent.PeerPictureChanged(p.optString("jid"), p.optBoolean("removed", false), p.optString("pictureId"))
            "labels.result" -> {
                val labelsArr = p.optJSONArray("labels")
                val labels = (0 until (labelsArr?.length() ?: 0)).mapNotNull { i ->
                    val o = labelsArr?.optJSONObject(i) ?: return@mapNotNull null
                    ChatDeskLabel(o.optString("id"), o.optString("name"), o.optInt("color", 0), o.optBoolean("active", true))
                }
                val memArr = p.optJSONArray("memberships")
                val memberships = (0 until (memArr?.length() ?: 0)).mapNotNull { i ->
                    val o = memArr?.optJSONObject(i) ?: return@mapNotNull null
                    ChatDeskLabelMembership(o.optString("labelId"), o.optString("chatJid"))
                }
                ChatDeskBridgeEvent.LabelsResult(
                    p.optString("requestId"), p.optBoolean("ok", false), p.optString("message"),
                    labels, memberships, p.optBoolean("synced", false)
                )
            }
            "label.action_result" -> ChatDeskBridgeEvent.LabelActionResult(
                p.optString("requestId"), p.optString("action"), p.optString("labelId"),
                p.optString("chatJid"), p.optBoolean("ok", false), p.optString("message")
            )
            "labels.changed" -> ChatDeskBridgeEvent.LabelsChanged(p.optString("kind"))
            "star.result" -> ChatDeskBridgeEvent.StarResult(
                p.optString("requestId"), p.optString("chatJid"), p.optString("messageId"),
                p.optBoolean("starred", false), p.optBoolean("ok", false), p.optString("message")
            )
            "message.starred" -> ChatDeskBridgeEvent.StarUpdated(
                p.optString("chatJid"), p.optString("messageId"), p.optBoolean("starred", false), p.optBoolean("fromMe", false)
            )
            "privacy.result" -> ChatDeskBridgeEvent.PrivacyResult(
                p.optString("requestId"), p.optBoolean("ok", false), p.optString("message"),
                if (p.optBoolean("ok", false)) ChatDeskWhatsAppPrivacy(
                    p.optString("readReceipts"), p.optString("online"), p.optString("lastSeen"),
                    p.optString("profile"), p.optString("status"), p.optString("groupAdd")
                ) else null
            )
            "privacy.set_result" -> ChatDeskBridgeEvent.PrivacySetResult(
                p.optString("requestId"), p.optString("category"), p.optString("value"),
                p.optBoolean("ok", false), p.optString("message")
            )
            "ephemeral.result" -> ChatDeskBridgeEvent.EphemeralResult(
                p.optString("requestId"), p.optString("chatJid"), p.optInt("seconds", 0),
                p.optBoolean("ok", false), p.optString("message")
            )
            "ephemeral.default_result" -> ChatDeskBridgeEvent.EphemeralDefaultResult(
                p.optString("requestId"), p.optInt("seconds", 0), p.optBoolean("ok", false), p.optString("message")
            )
            "linkpreviews.result" -> ChatDeskBridgeEvent.LinkPreviewsResult(
                p.optString("requestId"), p.optBoolean("disabled", false), p.optBoolean("ok", false), p.optString("message")
            )
            "avatar.result" -> ChatDeskBridgeEvent.AvatarResult(
                p.optString("requestId"), p.optString("jid"), p.optBoolean("ok", false), p.optString("status"),
                p.optString("url"), p.optString("pictureId"), p.optString("message")
            )
            "status.received" -> ChatDeskBridgeEvent.StatusReceived(
                ChatDeskStatusUpdate(
                    id = p.optString("id"), senderJid = p.optString("senderJid"), senderName = p.optString("senderName"),
                    timestamp = p.optLong("timestamp", 0L), text = p.optString("text"),
                    msgType = p.optString("msgType", "TEXT").ifBlank { "TEXT" }, durationSec = p.optInt("durationSec", 0)
                )
            )
            "status.view_result" -> ChatDeskBridgeEvent.StatusViewResult(
                p.optString("requestId"), p.optString("messageId"), p.optBoolean("ok", false), p.optString("message")
            )
            "status.sent" -> ChatDeskBridgeEvent.StatusSent(
                p.optString("requestId"), p.optString("id"), p.optString("text"), p.optBoolean("ok", false), p.optString("message")
            )
            "bridge.error" -> ChatDeskBridgeEvent.Failure(p.optString("message", "协议桥错误"))
            else -> ChatDeskBridgeEvent.Failure("未知事件：$type")
        }
    }

    fun reduce(current: ChatDeskBridgeSnapshot, eventType: String, envelopeJson: String): ChatDeskBridgeSnapshot =
        reduce(current, parse(eventType, envelopeJson))

    fun reduce(current: ChatDeskBridgeSnapshot, event: ChatDeskBridgeEvent): ChatDeskBridgeSnapshot = when (event) {
        is ChatDeskBridgeEvent.State -> current.copy(
            phase = event.phase, message = event.message.ifBlank { current.message },
            ownJid = event.ownJid.ifBlank { current.ownJid }, connected = event.phase == "connected",
            loggedIn = if (event.phase == "connected") true else if (event.phase == "logged_out") false else current.loggedIn,
            pairCode = if (event.phase == "connected") null else current.pairCode,
            qrCode = if (event.phase == "connected" || event.phase == "disconnected") null else current.qrCode,
            lastEventType = "bridge.state"
        )
        is ChatDeskBridgeEvent.Qr -> current.copy(qrCode = event.code, lastEventType = "pairing.qr")
        is ChatDeskBridgeEvent.PairCode -> current.copy(pairCode = event.code, lastEventType = "pairing.code")
        is ChatDeskBridgeEvent.MessageReceived -> current.copy(lastEventType = "message.received")
        is ChatDeskBridgeEvent.MessageSent -> current.copy(lastEventType = "message.sent")
        is ChatDeskBridgeEvent.Receipt -> current.copy(lastEventType = "message.receipt")
        is ChatDeskBridgeEvent.Reaction -> current.copy(lastEventType = "message.reaction")
        is ChatDeskBridgeEvent.Edited -> current.copy(lastEventType = "message.edited")
        is ChatDeskBridgeEvent.Revoked -> current.copy(lastEventType = "message.revoked")
        is ChatDeskBridgeEvent.ChatHistory -> current.copy(lastEventType = "chat.history")
        is ChatDeskBridgeEvent.HistoryProgress -> current.copy(lastEventType = "history.progress")
        is ChatDeskBridgeEvent.ContactNames -> current.copy(lastEventType = "contacts.names")
        is ChatDeskBridgeEvent.IdentityMappings -> current.copy(lastEventType = "identity.mappings")
is ChatDeskBridgeEvent.MediaDownloaded -> current.copy(lastEventType = "media.downloaded")
is ChatDeskBridgeEvent.ContactResolved -> current.copy(lastEventType = "contact.resolved")
is ChatDeskBridgeEvent.MediaFailed -> current.copy(lastEventType = "media.failed")
is ChatDeskBridgeEvent.ChatActionResult -> current.copy(lastEventType = "chat.action_result")
is ChatDeskBridgeEvent.BlockResult -> current.copy(lastEventType = "contact.block_result")
is ChatDeskBridgeEvent.BlockState -> current.copy(lastEventType = "contact.block_state")
is ChatDeskBridgeEvent.PushNameResult -> current.copy(lastEventType = "profile.push_name_result")
is ChatDeskBridgeEvent.AboutResult -> current.copy(lastEventType = "profile.about_result")
is ChatDeskBridgeEvent.ChatLocked -> current.copy(lastEventType = "chat.lock_updated")
is ChatDeskBridgeEvent.ReportResult -> current.copy(lastEventType = "report.result")
is ChatDeskBridgeEvent.ContactActionResult -> current.copy(lastEventType = "contact.action_result")
is ChatDeskBridgeEvent.PollUpdated -> current.copy(lastEventType = "poll.updated")
is ChatDeskBridgeEvent.PollVoteResult -> current.copy(lastEventType = "poll.vote_result")
is ChatDeskBridgeEvent.GroupInfoResult -> current.copy(lastEventType = "group.info_result")
is ChatDeskBridgeEvent.GroupListResult -> current.copy(lastEventType = "group.list_result")
is ChatDeskBridgeEvent.GroupActionResult -> current.copy(lastEventType = "group.action_result")
is ChatDeskBridgeEvent.GroupChanged -> current.copy(lastEventType = "group.changed")
is ChatDeskBridgeEvent.PeerInfoResult -> current.copy(lastEventType = "contact.info_result")
is ChatDeskBridgeEvent.PeerPresence -> current.copy(lastEventType = "contact.presence")
is ChatDeskBridgeEvent.ChatPresence -> current.copy(lastEventType = "chat.presence")
is ChatDeskBridgeEvent.PeerAboutUpdated -> current.copy(lastEventType = "contact.about_updated")
is ChatDeskBridgeEvent.PeerPictureChanged -> current.copy(lastEventType = "contact.picture_changed")
is ChatDeskBridgeEvent.LabelsResult -> current.copy(lastEventType = "labels.result")
is ChatDeskBridgeEvent.LabelActionResult -> current.copy(lastEventType = "label.action_result")
is ChatDeskBridgeEvent.LabelsChanged -> current.copy(lastEventType = "labels.changed")
is ChatDeskBridgeEvent.StarResult -> current.copy(lastEventType = "star.result")
is ChatDeskBridgeEvent.StarUpdated -> current.copy(lastEventType = "message.starred")
is ChatDeskBridgeEvent.PrivacyResult -> current.copy(lastEventType = "privacy.result")
is ChatDeskBridgeEvent.PrivacySetResult -> current.copy(lastEventType = "privacy.set_result")
is ChatDeskBridgeEvent.EphemeralResult -> current.copy(lastEventType = "ephemeral.result")
is ChatDeskBridgeEvent.EphemeralDefaultResult -> current.copy(lastEventType = "ephemeral.default_result")
is ChatDeskBridgeEvent.LinkPreviewsResult -> current.copy(lastEventType = "linkpreviews.result")
is ChatDeskBridgeEvent.AvatarResult -> current.copy(lastEventType = "avatar.result")
is ChatDeskBridgeEvent.StatusReceived -> current.copy(lastEventType = "status.received")
is ChatDeskBridgeEvent.StatusViewResult -> current.copy(lastEventType = "status.view_result")
is ChatDeskBridgeEvent.StatusSent -> current.copy(lastEventType = "status.sent")
// `bridge.error` is also emitted by ordinary actions (send/edit/download/block/profile failures).
// It must not masquerade as a transport disconnect; only an explicit `bridge.state` event may change
// phase/connected/loggedIn. The message is still surfaced for diagnostics and Toast feedback.
is ChatDeskBridgeEvent.Failure -> current.copy(message = event.message, lastEventType = "bridge.error")
}
}
