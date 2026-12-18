package com.ctomall.chatdesk

import android.content.Context
import android.os.Handler
import android.os.Looper
import android.util.Log
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.wa.bridge.whatsbridge.NativeBridgeCallback
import com.wa.bridge.whatsbridge.Whatsbridge
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import org.json.JSONObject
import java.util.concurrent.atomic.AtomicBoolean

data class WuppBridgeState(
    val phase: String = "idle",
    val qrCode: String? = null,
    val pairCode: String? = null,
    val ownJid: String = "",
    val message: String = "",
    val busy: Boolean = false,
    val eventCount: Int = 0
)

/** Pure event reducer so Wupp's native JSON event contract can be tested without loading the library. */
internal fun reduceWuppBridgeEvent(current: WuppBridgeState, eventType: String, payloadJson: String): WuppBridgeState {
    val json = runCatching { JSONObject(payloadJson) }.getOrDefault(JSONObject())
    val next = current.copy(eventCount = current.eventCount + 1)
    return when (eventType) {
        "QR" -> {
            val code = json.optString("code")
            if (code.isBlank()) current else next.copy(
                phase = "qr", qrCode = code, pairCode = null,
                message = "用手机 WhatsApp 扫描二维码", busy = false
            )
        }
        "PAIR_CODE" -> {
            val code = json.optString("code")
            if (code.isBlank()) current else next.copy(
                phase = "pairCode", pairCode = code, qrCode = null,
                message = "请在手机 WhatsApp 中输入配对码", busy = false
            )
        }
        "CONNECTION_STATE" -> when (val state = json.optString("state")) {
            "PAIRED" -> next.copy(
                phase = "paired", qrCode = null, pairCode = null,
                ownJid = json.optString("ownJid").ifBlank { current.ownJid },
                message = "配对成功，正在完成登录…", busy = true
            )
            "CONNECTED" -> {
                val logged = json.optBoolean("isLoggedIn", true)
                next.copy(
                    phase = if (logged) "connected" else "paired",
                    qrCode = null, pairCode = null,
                    ownJid = json.optString("ownJid").ifBlank { current.ownJid },
                    message = if (logged) "已连接到 WhatsApp" else "正在完成登录…", busy = !logged
                )
            }
            "QR_EXPIRED" -> next.copy(
                phase = "expired", qrCode = null, busy = false,
                message = "二维码已过期，请重新生成"
            )
            "CONNECT_FAILURE" -> next.copy(
                phase = "error", qrCode = null, pairCode = null, busy = false,
                message = json.optString("reason").ifBlank { json.optString("message") }.ifBlank { "连接失败" }
            )
            "DISCONNECTED" -> next.copy(
                phase = "disconnected", qrCode = null, busy = false, message = "连接已断开"
            )
            "LOGGED_OUT" -> next.copy(
                phase = "loggedOut", qrCode = null, pairCode = null, ownJid = "", busy = false,
                message = "已退出登录并移除此设备会话"
            )
            "RATE_LIMITED" -> next.copy(
                phase = "error", qrCode = null, pairCode = null, busy = false,
                message = "请求过于频繁，请稍后再试" + json.optString("reason").takeIf { it.isNotBlank() }?.let { "：$it" }.orEmpty()
            )
            "STREAM_REPLACED" -> next.copy(
                phase = "error", qrCode = null, pairCode = null, busy = false,
                message = "连接已被另一个活动会话替换"
            )
            "TEMPORARY_BAN" -> next.copy(
                phase = "error", qrCode = null, pairCode = null, busy = false,
                message = "账号暂时受到限制，请先在官方 WhatsApp 检查账号状态"
            )
            "CLIENT_OUTDATED" -> next.copy(
                phase = "error", qrCode = null, pairCode = null, busy = false,
                message = "协议桥版本被服务器拒绝，需要更新原生库"
            )
            else -> next
        }
        else -> next
    }
}

/**
 * Holds the single native client runtime in this process and turns Wupp's JSON callback
 * stream into observable UI state. Networking starts only when the user opens the linker.
 */
class WuppBridgeManager private constructor(context: Context) {
    private val app = context.applicationContext
    private val main = Handler(Looper.getMainLooper())
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val initLock = Any()
    private val starting = AtomicBoolean(false)
    @Volatile private var initialized = false
    @Volatile private var socialSyncedFor = ""
    private val privacyPrefs = app.getSharedPreferences("wupp_privacy", Context.MODE_PRIVATE)
    var ghostPresence by mutableStateOf(privacyPrefs.getBoolean("ghost_presence", false))
        private set
    var sendReadReceipts by mutableStateOf(privacyPrefs.getBoolean("send_read_receipts", true))
        private set

    var state by mutableStateOf(WuppBridgeState())
        private set

    private fun update(block: (WuppBridgeState) -> WuppBridgeState) {
        if (Looper.myLooper() == Looper.getMainLooper()) state = block(state)
        else main.post { state = block(state) }
    }

    private fun onNativeEvent(type: String, payload: String) {
        if (type == "BRIDGE_LOG") {
            Log.d("WuppBridge", payload.take(600))
            val text = runCatching { JSONObject(payload).optString("msg") }.getOrDefault("")
            if (text.contains("Failed to connect") || text.contains("HTTP request timed out")) {
                main.post {
                    if (state.phase in setOf("starting", "requestingCode", "paired")) {
                        state = state.copy(
                            phase = "error", busy = false,
                            message = "原生协议桥已启动，但连接 WhatsApp 超时。请检查设备网络或代理后重试。"
                        )
                    }
                }
            }
            return
        }
        main.post {
            state = reduceWuppBridgeEvent(state, type, payload)
            WuppDataStore.get(app).ingest(type, payload)
            if (type == "CONNECTION_STATE") maybeAutoSyncSocial()
        }
    }

    private fun toast(text: String) {
        main.post { android.widget.Toast.makeText(app, text, android.widget.Toast.LENGTH_SHORT).show() }
    }

    /** Loads the library and starts Wupp's bot runner, which requests a QR code when not linked. */
    fun start() {
        synchronized(initLock) {
            if (initialized || !starting.compareAndSet(false, true)) return
        }
        update {
            it.copy(
                phase = "starting", qrCode = null, pairCode = null, busy = true,
                message = "正在初始化原生协议桥…"
            )
        }
        scope.launch {
            try {
                if (!Whatsbridge.isNativeLoaded) {
                    throw IllegalStateException(Whatsbridge.nativeLoadError?.message ?: "whatsbridge_rs 未加载")
                }
                Whatsbridge.initialize(app.filesDir.absolutePath, NativeBridgeCallback { type, payload -> onNativeEvent(type, payload) })
                runCatching { Whatsbridge.setGhostPresence(ghostPresence) }
                initialized = true
                starting.set(false)
                update {
                    if (it.phase == "starting") it.copy(message = "正在连接 WhatsApp，等待二维码…", busy = true) else it
                }
            } catch (t: Throwable) {
                starting.set(false)
                update {
                    it.copy(
                        phase = "error", qrCode = null, pairCode = null, busy = false,
                        message = "协议桥初始化失败：${t.message ?: t.javaClass.simpleName}"
                    )
                }
            }
        }
    }

    /**
     * Requests the 8-character phone link code. Wupp's native method blocks until WhatsApp
     * answers, so it must run on the IO dispatcher. Pairing still has to be confirmed on the phone.
     */
    fun requestPairCode(input: String) {
        val digits = input.filter { it.isDigit() }
        if (digits.length < 7) {
            update { it.copy(message = "请输入含国家代码的手机号（至少 7 位数字）") }
            return
        }
        if (!initialized) {
            start()
            update { it.copy(message = "正在初始化协议桥，请稍候再获取配对口令") }
            return
        }
        if (state.busy) return
        update { it.copy(busy = true, qrCode = null, pairCode = null, phase = "requestingCode", message = "正在向 WhatsApp 请求配对码…") }
        scope.launch {
            try {
                val code = Whatsbridge.pairWithPhoneNumber(digits)
                if (code.isBlank()) {
                    update { it.copy(phase = "error", busy = false, message = "没有收到配对码，请重试") }
                } else {
                    update { it.copy(phase = "pairCode", pairCode = code, qrCode = null, busy = false, message = "请在手机 WhatsApp 中输入配对码") }
                }
            } catch (t: Throwable) {
                update {
                    it.copy(
                        phase = "error", qrCode = null, pairCode = null, busy = false,
                        message = "无法获取配对码：${t.message ?: t.javaClass.simpleName}"
                    )
                }
            }
        }
    }

    /** Resets the socket / asks the runner to reconnect after a QR expiry or disconnect. */
    fun reconnect() {
        if (!initialized) {
            start()
            return
        }
        update { it.copy(phase = "starting", qrCode = null, pairCode = null, busy = true, message = "正在重新连接 WhatsApp…") }
        scope.launch {
            try {
                Whatsbridge.resetSocket()
                Whatsbridge.connect()
            } catch (t: Throwable) {
                update {
                    it.copy(
                        phase = "error", busy = false,
                        message = "重新连接失败：${t.message ?: t.javaClass.simpleName}。可尝试重启应用后再连接。"
                    )
                }
            }
        }
    }

    fun disconnect() {
        if (!initialized) return
        update { it.copy(busy = true, message = "正在断开连接…") }
        scope.launch {
            runCatching { Whatsbridge.disconnect() }
            update { it.copy(phase = "disconnected", qrCode = null, pairCode = null, busy = false, message = "已断开连接（登录会话仍保存在本机）") }
        }
    }

    fun logout() {
        if (!initialized) return
        update { it.copy(busy = true, message = "正在退出登录并移除设备会话…") }
        scope.launch {
            try {
                Whatsbridge.logout()
                WuppDataStore.get(app).reset()
                update {
                    it.copy(
                        phase = "loggedOut", qrCode = null, pairCode = null, ownJid = "", busy = false,
                        message = "已退出登录并移除此设备会话"
                    )
                }
            } catch (t: Throwable) {
                update {
                    it.copy(busy = false, phase = "error", message = "退出登录失败：${t.message ?: t.javaClass.simpleName}")
                }
            }
        }
    }

    private fun sendTextPending(chatJid: String, id: String, text: String, quotedId: String, quotedSender: String, quotedBody: String) {
        scope.launch {
            try {
                Whatsbridge.sendTextMessage(
                    chatJid = chatJid, text = text, quotedId = quotedId, quotedSender = quotedSender,
                    quotedBody = quotedBody, messageId = id, forwardingScore = Whatsbridge.NOT_FORWARDED
                )
                main.post { WuppDataStore.get(app).markOutbound(chatJid, id, "SENT") }
            } catch (t: Throwable) {
                val message = t.message ?: t.javaClass.simpleName
                main.post { WuppDataStore.get(app).markOutbound(chatJid, id, "FAILED", message) }
            }
        }
    }

    /** Creates a local PENDING bubble, then sends it through the real Wupp bridge. */
    fun sendText(chatJid: String, input: String, quotedId: String = "", quotedSender: String = "", quotedBody: String = "") {
        val text = input.trim()
        if (text.isEmpty()) return
        if (state.phase != "connected" || !initialized) {
            toast("尚未连接 WhatsApp，消息未发送")
            return
        }
        val id = runCatching { Whatsbridge.generateMessageId() }.getOrNull().orEmpty().ifBlank { "local-${System.currentTimeMillis()}" }
        WuppDataStore.get(app).enqueueLocalText(chatJid, id, text, quotedId, quotedSender, quotedBody)
        sendTextPending(chatJid, id, text, quotedId, quotedSender, quotedBody)
    }

    fun retrySend(chatJid: String, id: String) {
        if (state.phase != "connected") { toast("尚未连接 WhatsApp，无法重试"); return }
        val repo = WuppDataStore.get(app)
        val m = repo.message(chatJid, id) ?: return
        if (!m.fromMe || m.msgType.uppercase() != "TEXT" || m.deleted) return
        repo.markOutbound(chatJid, id, "PENDING")
        sendTextPending(chatJid, id, m.text, m.quotedId, m.quotedSender, m.quotedBody)
    }

    fun editMessage(chatJid: String, messageId: String, newText: String) {
        val text = newText.trim()
        if (text.isEmpty() || state.phase != "connected" || !initialized) { toast("尚未连接或内容为空，未编辑"); return }
        scope.launch {
            try {
                Whatsbridge.editMessage(chatJid, messageId, text)
                main.post { WuppDataStore.get(app).applyLocalEdit(chatJid, messageId, text) }
            } catch (t: Throwable) { toast("编辑失败：${t.message ?: t.javaClass.simpleName}") }
        }
    }

    fun revokeMessage(chatJid: String, messageId: String) {
        if (state.phase != "connected" || !initialized) { toast("尚未连接 WhatsApp，未撤回"); return }
        scope.launch {
            try {
                Whatsbridge.revokeMessage(chatJid, messageId)
                main.post { WuppDataStore.get(app).applyLocalRevoke(chatJid, messageId) }
            } catch (t: Throwable) { toast("撤回失败：${t.message ?: t.javaClass.simpleName}") }
        }
    }

    fun sendReaction(chatJid: String, targetId: String, senderJid: String, fromMe: Boolean, emoji: String) {
        if (state.phase != "connected" || !initialized) { toast("尚未连接 WhatsApp，未发送表情反应"); return }
        scope.launch {
            try {
                Whatsbridge.sendReaction(chatJid, targetId, senderJid, fromMe, emoji)
                main.post { WuppDataStore.get(app).applyLocalReaction(chatJid, targetId, emoji) }
            } catch (t: Throwable) { toast("反应发送失败：${t.message ?: t.javaClass.simpleName}") }
        }
    }

    fun sendPoll(chatJid: String, question: String, options: List<String>, multiple: Boolean) {
        val q = question.trim()
        val cleaned = options.map { it.trim() }.filter { it.isNotBlank() }.distinct()
        if (q.isEmpty() || cleaned.size !in 2..12) { toast("投票需要一个问题，以及 2 到 12 个不同选项"); return }
        if (state.phase != "connected" || !initialized) { toast("尚未连接 WhatsApp，投票未发送"); return }
        val optionsJson = org.json.JSONArray(cleaned).toString()
        scope.launch {
            try {
                val id = Whatsbridge.sendPoll(chatJid, q, optionsJson, multiple)
                if (id.isBlank()) throw IllegalStateException("没有收到投票消息 ID")
                main.post {
                    WuppDataStore.get(app).applyLocalPoll(chatJid, id, q, cleaned, multiple)
                    toast("投票已发送")
                }
            } catch (t: Throwable) { toast("投票发送失败：${t.message ?: t.javaClass.simpleName}") }
        }
    }

    fun votePoll(chatJid: String, pollId: String, options: List<String>) {
        if (state.phase != "connected" || !initialized) { toast("尚未连接 WhatsApp，未投票"); return }
        val optionsJson = org.json.JSONArray(options).toString()
        scope.launch {
            try {
                Whatsbridge.votePoll(pollId, optionsJson)
                main.post { WuppDataStore.get(app).applyLocalPollVote(chatJid, pollId, options) }
            } catch (t: Throwable) { toast("投票失败：${t.message ?: t.javaClass.simpleName}") }
        }
    }

    private fun sendMediaPending(chatJid: String, id: String, filePath: String, mime: String, caption: String, quotedId: String, quotedSender: String, quotedBody: String) {
        scope.launch {
            try {
                val sentId = Whatsbridge.sendMediaMessage(
                    chatJid = chatJid, filePath = filePath, mimeType = mime, caption = caption, qualityMode = "standard",
                    isVoiceNote = false, durationSec = 0, waveformCsv = "", quotedId = quotedId, quotedSender = quotedSender,
                    quotedBody = quotedBody, messageId = id, forwardingScore = Whatsbridge.NOT_FORWARDED, reuseMediaFromId = ""
                )
                if (sentId.isBlank()) throw IllegalStateException("没有收到媒体消息 ID")
                main.post { WuppDataStore.get(app).markOutbound(chatJid, id, "SENT") }
            } catch (t: Throwable) {
                val message = t.message ?: t.javaClass.simpleName
                main.post { WuppDataStore.get(app).markOutbound(chatJid, id, "FAILED", message) }
            }
        }
    }

    /** Sends a local file through Wupp native media upload; caption and reply quote are real message fields. */
    fun sendMedia(chatJid: String, filePath: String, fileName: String, mimeType: String, caption: String = "", quotedId: String = "", quotedSender: String = "", quotedBody: String = "") {
        if (state.phase != "connected" || !initialized) { toast("尚未连接 WhatsApp，媒体未发送"); return }
        val file = java.io.File(filePath)
        if (!file.isFile || file.length() <= 0L) { toast("无法读取要发送的文件"); return }
        val mime = mimeType.ifBlank { "application/octet-stream" }
        val type = when {
            mime.startsWith("image/") -> "IMAGE"
            mime.startsWith("video/") -> "VIDEO"
            mime.startsWith("audio/") -> "AUDIO"
            else -> "DOCUMENT"
        }
        val id = runCatching { Whatsbridge.generateMessageId() }.getOrNull().orEmpty().ifBlank { "local-${System.currentTimeMillis()}" }
        WuppDataStore.get(app).enqueueLocalMedia(chatJid, id, type, mime, fileName, filePath, file.length(), caption.trim(), quotedId, quotedSender, quotedBody)
        sendMediaPending(chatJid, id, filePath, mime, caption.trim(), quotedId, quotedSender, quotedBody)
    }

    fun requestMediaDownload(chatJid: String, message: WuppMessage) {
        if (state.phase != "connected" || !initialized) { toast("尚未连接 WhatsApp，无法下载媒体"); return }
        if (message.mediaPath.isNotBlank() && java.io.File(message.mediaPath).isFile) return
        val repo = WuppDataStore.get(app)
        repo.markMediaStatus(chatJid, message.id, "DOWNLOADING")
        scope.launch {
            try {
                Whatsbridge.requestMediaDownload(chatJid, message.senderJid, message.id, message.timestamp)
            } catch (t: Throwable) {
                val error = t.message ?: t.javaClass.simpleName
                main.post { repo.markMediaStatus(chatJid, message.id, "FAILED", error) }
            }
        }
    }

    private fun maybeAutoSyncSocial() {
        if (state.phase != "connected" || !initialized) return
        val repo = WuppDataStore.get(app)
        val own = repo.data.selfJid.ifBlank { state.ownJid }
        if (own.isBlank() || socialSyncedFor == own) return
        socialSyncedFor = own
        scope.launch {
            runCatching { Whatsbridge.syncContactsAndAvatars("") }
            runCatching { fetchOwnProfileBlocking() }
        }
    }

    fun syncContacts() {
        if (state.phase != "connected" || !initialized) { toast("尚未连接 WhatsApp，无法同步联系人"); return }
        scope.launch {
            try {
                Whatsbridge.syncContactsAndAvatars("")
                toast("已请求同步联系人和头像")
            } catch (t: Throwable) { toast("联系人同步失败：${t.message ?: t.javaClass.simpleName}") }
        }
    }

    private fun fetchOwnProfileBlocking(): Boolean {
        val json = Whatsbridge.getOwnProfileJson()
        if (json.isBlank()) return false
        val o = JSONObject(json)
        val profile = WuppProfile(
            ownJid = o.optString("ownJid"), phone = o.optString("phone"), pushName = o.optString("pushName"),
            about = o.optString("about"), avatarPath = o.optString("avatarPath"), username = o.optString("username")
        )
        main.post { WuppDataStore.get(app).applyOwnProfile(profile) }
        return true
    }

    fun refreshOwnProfile() {
        if (state.phase != "connected" || !initialized) { toast("尚未连接 WhatsApp，无法读取资料"); return }
        scope.launch {
            try {
                if (!fetchOwnProfileBlocking()) toast("没有读取到个人资料")
            } catch (t: Throwable) { toast("个人资料读取失败：${t.message ?: t.javaClass.simpleName}") }
        }
    }

    fun refreshAvatar(jid: String) {
        if (state.phase != "connected" || !initialized) { toast("尚未连接 WhatsApp，无法获取头像"); return }
        scope.launch {
            try {
                val path = Whatsbridge.fetchFullProfilePicture(jid)
                main.post {
                    if (path.isNotBlank()) WuppDataStore.get(app).applyContactProfile(jid, path, "")
                    else toast("没有获取到头像")
                }
            } catch (t: Throwable) { toast("头像获取失败：${t.message ?: t.javaClass.simpleName}") }
        }
    }

    fun setContactBlocked(jid: String, blocked: Boolean) {
        if (state.phase != "connected" || !initialized) { toast("尚未连接 WhatsApp，无法修改拉黑状态"); return }
        scope.launch {
            try {
                Whatsbridge.setContactBlocked(jid, blocked)
                main.post {
                    WuppDataStore.get(app).markBlocked(jid, blocked)
                    toast(if (blocked) "已向 WhatsApp 设置拉黑" else "已解除拉黑")
                }
            } catch (t: Throwable) { toast("拉黑操作失败：${t.message ?: t.javaClass.simpleName}") }
        }
    }

    fun refreshGroupInfo(groupJid: String) {
        if (state.phase != "connected" || !initialized) { toast("尚未连接 WhatsApp，无法读取群资料"); return }
        scope.launch {
            try {
                val raw = Whatsbridge.getGroupInfoJson(groupJid)
                if (raw.isBlank()) { toast("没有读取到群资料"); return@launch }
                val o = JSONObject(raw)
                val participants = mutableListOf<WuppParticipant>()
                o.optJSONArray("participants")?.let { arr ->
                    for (i in 0 until arr.length()) {
                        val p = arr.optJSONObject(i) ?: continue
                        val pjid = wuppNormJid(p.optString("jid"))
                        if (pjid.isBlank()) continue
                        participants += WuppParticipant(
                            jid = pjid, phoneJid = wuppNormJid(p.optString("phoneJid")),
                            isAdmin = p.optBoolean("isAdmin", false), isSuperAdmin = p.optBoolean("isSuperAdmin", false)
                        )
                    }
                }
                val group = WuppGroup(
                    jid = wuppNormJid(o.optString("jid")).ifBlank { groupJid }, name = o.optString("subject"),
                    description = o.optString("description"), isLocked = o.optBoolean("isLocked", false),
                    isAnnounce = o.optBoolean("isAnnounce", false), isCommunityParent = o.optBoolean("isParent", false),
                    parentJid = wuppNormJid(o.optString("parentJid")), participantCount = o.optInt("participantCount", participants.size),
                    inviteLink = o.optString("inviteLink"), participants = participants
                )
                main.post {
                    // Keep any names already learned from contact sync; applyGroupInfo merges by JID.
                    WuppDataStore.get(app).applyGroupInfo(group)
                }
            } catch (t: Throwable) { toast("群资料读取失败：${t.message ?: t.javaClass.simpleName}") }
        }
    }

    fun markStatusViewed(status: WuppStatus) {
        val repo = WuppDataStore.get(app)
        repo.markStatusViewed(status.id)
        if (state.phase != "connected" || !initialized || status.isFromMe || !sendReadReceipts) return
        scope.launch { runCatching { Whatsbridge.markReadManual("status@broadcast", status.senderJid, status.id) } }
    }

    fun requestStatusDownload(status: WuppStatus) {
        if (state.phase != "connected" || !initialized) { toast("尚未连接 WhatsApp，无法下载状态媒体"); return }
        if (status.mediaPath.isNotBlank() && java.io.File(status.mediaPath).isFile) return
        val repo = WuppDataStore.get(app)
        repo.markStatusMedia(status.id, "DOWNLOADING")
        scope.launch {
            try {
                Whatsbridge.requestMediaDownload("status@broadcast", status.senderJid, status.id, status.timestamp)
            } catch (t: Throwable) {
                main.post { repo.markStatusMedia(status.id, "FAILED", t.message ?: t.javaClass.simpleName) }
            }
        }
    }

    fun replyToStatus(status: WuppStatus, text: String) {
        val reply = text.trim()
        if (reply.isEmpty()) return
        if (state.phase != "connected" || !initialized || status.isFromMe) { toast("只能回复已连接账号收到的他人状态"); return }
        scope.launch {
            try {
                Whatsbridge.sendStatusReply(status.senderJid, status.id, reply, status.msgType, status.caption.ifBlank { status.text }, false)
                toast("已回复状态")
            } catch (t: Throwable) { toast("状态回复失败：${t.message ?: t.javaClass.simpleName}") }
        }
    }

    fun reactToStatus(status: WuppStatus, emoji: String) {
        if (state.phase != "connected" || !initialized || status.isFromMe) { toast("只能对他人状态发送表情反应"); return }
        scope.launch {
            try {
                Whatsbridge.sendStatusReaction(status.senderJid, status.id, emoji)
                toast("已发送状态反应")
            } catch (t: Throwable) { toast("状态反应失败：${t.message ?: t.javaClass.simpleName}") }
        }
    }

    fun setPinned(chatJid: String, pinned: Boolean) {
        if (state.phase != "connected" || !initialized) { toast("尚未连接 WhatsApp，无法修改置顶"); return }
        scope.launch {
            try {
                Whatsbridge.pinChat(chatJid, pinned)
                main.post { WuppDataStore.get(app).applyChatFlags(chatJid, pinned = if (pinned) 1 else 0); toast(if (pinned) "已置顶会话" else "已取消置顶") }
            } catch (t: Throwable) { toast("置顶操作失败：${t.message ?: t.javaClass.simpleName}") }
        }
    }

    fun setMuted(chatJid: String, muted: Boolean) {
        if (state.phase != "connected" || !initialized) { toast("尚未连接 WhatsApp，无法修改静音"); return }
        scope.launch {
            try {
                Whatsbridge.muteChat(chatJid, muted)
                main.post { WuppDataStore.get(app).applyChatFlags(chatJid, muted = muted); toast(if (muted) "已静音会话" else "已取消静音") }
            } catch (t: Throwable) { toast("静音操作失败：${t.message ?: t.javaClass.simpleName}") }
        }
    }

    fun setArchived(chatJid: String, archived: Boolean) {
        if (state.phase != "connected" || !initialized) { toast("尚未连接 WhatsApp，无法修改归档"); return }
        scope.launch {
            try {
                Whatsbridge.archiveChat(chatJid, archived)
                main.post { WuppDataStore.get(app).applyChatFlags(chatJid, archived = archived); toast(if (archived) "已归档会话" else "已取消归档") }
            } catch (t: Throwable) { toast("归档操作失败：${t.message ?: t.javaClass.simpleName}") }
        }
    }

    fun updateGhostPresence(enabled: Boolean) {
        privacyPrefs.edit().putBoolean("ghost_presence", enabled).apply()
        ghostPresence = enabled
        if (initialized) {
            scope.launch {
                try { Whatsbridge.setGhostPresence(enabled) }
                catch (t: Throwable) { toast("幽灵在线设置失败：${t.message ?: t.javaClass.simpleName}") }
            }
        }
        toast(if (enabled) "已开启幽灵在线" else "已关闭幽灵在线")
    }

    fun updateSendReadReceipts(enabled: Boolean) {
        privacyPrefs.edit().putBoolean("send_read_receipts", enabled).apply()
        sendReadReceipts = enabled
        toast(if (enabled) "将发送真实已读回执" else "已读回执仅保留本机")
    }

    /** Explicitly opening a chat marks recent incoming messages read and sends Wupp's manual read receipt when connected. */
    fun markChatRead(chatJid: String) {
        val repo = WuppDataStore.get(app)
        val incoming = repo.data.messages[chatJid].orEmpty().filter { !it.fromMe }.takeLast(25)
        repo.markRead(chatJid)
        if (state.phase != "connected" || !initialized || incoming.isEmpty() || !sendReadReceipts) return
        val isGroup = chatJid.endsWith("@g.us")
        scope.launch {
            incoming.groupBy { if (isGroup) it.senderJid else "" }.forEach { (sender, list) ->
                runCatching { Whatsbridge.markReadManual(chatJid, sender, list.joinToString(",") { it.id }) }
            }
        }
    }

    companion object {
        @Volatile private var instance: WuppBridgeManager? = null
        fun get(context: Context): WuppBridgeManager =
            instance ?: synchronized(this) {
                instance ?: WuppBridgeManager(context).also { instance = it }
            }
    }
}
