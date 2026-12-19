package com.ctomall.chatdesk

import android.content.Context
import android.os.Handler
import android.os.Looper
import android.widget.Toast
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.ctomall.chatdesk.bridge.ChatDeskBridgeEvent
import com.ctomall.chatdesk.bridge.ChatDeskBridgeSnapshot
import com.ctomall.chatdesk.bridge.ChatDeskContactResolution
import com.ctomall.chatdesk.bridge.ChatDeskEventEnvelope
import com.ctomall.chatdesk.bridge.ChatDeskNativeBridge
import com.ctomall.chatdesk.bridge.ChatDeskGroupInfo
import com.ctomall.chatdesk.bridge.ChatDeskGroupSummary
import com.ctomall.chatdesk.bridge.ChatDeskPeerInfo
import com.ctomall.chatdesk.bridge.ChatDeskPeerPresence
import com.ctomall.chatdesk.bridge.ChatDeskChatPresence
import com.ctomall.chatdesk.bridge.ChatDeskLabel
import com.ctomall.chatdesk.bridge.ChatDeskWhatsAppPrivacy
import com.ctomall.chatdesk.bridge.ChatDeskStatusUpdate
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.serialization.json.Json
import java.io.File

/**
 * ChatDesk's own bridge manager. It consumes only the ChatDesk event envelope from
 * `libchatdesk_bridge.so` and keeps a small UI cache for the v4.0.0 core flow.
 */
class ChatDeskBridgeManager private constructor(context: Context, private val chatPort: ChatBridgePort = NativeChatBridgePort) {
    private val app = context.applicationContext
    private val main = Handler(Looper.getMainLooper())
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }
    private val file = File(app.filesDir, "chatdesk_bridge_ui.json")
    private val lock = Any()
    private val saveGate = ChatDeskSaveGate()
    @Volatile private var initialized = false
    private var activeChatJid: String? = null

    var state by mutableStateOf(ChatDeskBridgeSnapshot())
        private set
    var cache by mutableStateOf(loadCache())
        private set
var historyProgress by mutableStateOf("")
private set
var contactResolution by mutableStateOf<ChatDeskContactResolution?>(null)
private set
var pendingChatActions by mutableStateOf<Map<String, String>>(emptyMap())
    private set
var pendingBlockRequests by mutableStateOf<Map<String, PendingBlockRequest>>(emptyMap())
    private set
var pendingPollVotes by mutableStateOf<Set<String>>(emptySet())
    private set
var groupInfo by mutableStateOf<Map<String, ChatDeskGroupInfo>>(emptyMap())
    private set
var groupList by mutableStateOf<List<ChatDeskGroupSummary>>(emptyList())
    private set
var pendingGroupActions by mutableStateOf<Set<String>>(emptySet())
    private set
var peerInfo by mutableStateOf<Map<String, ChatDeskPeerInfo>>(emptyMap())
    private set
var peerPresence by mutableStateOf<Map<String, ChatDeskPeerPresence>>(emptyMap())
    private set
var chatPresence by mutableStateOf<Map<String, ChatDeskChatPresence>>(emptyMap())
    private set
var labels by mutableStateOf<List<ChatDeskLabel>>(emptyList())
    private set
var labelMemberships by mutableStateOf<Set<String>>(emptySet())
    private set
var pendingLabelActions by mutableStateOf<Set<String>>(emptySet())
    private set
var pendingStars by mutableStateOf<Set<String>>(emptySet())
    private set
var whatsappPrivacy by mutableStateOf<ChatDeskWhatsAppPrivacy?>(null)
    private set
var pendingPrivacy by mutableStateOf<Set<String>>(emptySet())
    private set
var ephemeralByChat by mutableStateOf<Map<String, Int>>(emptyMap())
    private set
var defaultEphemeralSeconds by mutableStateOf<Int?>(null)
    private set
var linkPreviewsDisabled by mutableStateOf<Boolean?>(null)
    private set
var pendingEphemeral by mutableStateOf<Set<String>>(emptySet())
    private set
var avatarPaths by mutableStateOf<Map<String, String>>(emptyMap())
    private set
var statusUpdates by mutableStateOf<List<ChatDeskStatusUpdate>>(emptyList())
    private set
var viewedStatusIds by mutableStateOf<Set<String>>(emptySet())
    private set
var statusReactions by mutableStateOf<Map<String, String>>(emptyMap())
    private set
var pendingStatusViews by mutableStateOf<Set<String>>(emptySet())
    private set
var pendingStatusPost by mutableStateOf(false)
    private set
var statusMediaPaths by mutableStateOf<Map<String, String>>(emptyMap())
    private set
var pendingStatusMedia by mutableStateOf<Set<String>>(emptySet())
    private set
var profileUi by mutableStateOf(ChatDeskProfileUi())
    private set

    val isNativeLoaded: Boolean get() = ChatDeskNativeBridge.isLoaded
    val nativeError: String get() = ChatDeskNativeBridge.loadError?.message.orEmpty()
    val nativeVersion: String get() = ChatDeskNativeBridge.version()

    private fun loadCache(): ChatDeskBridgeCache = runCatching {
        if (!file.isFile) ChatDeskBridgeCache() else {
            val raw = json.decodeFromString(ChatDeskBridgeCache.serializer(), file.readText())
            // Migrate legacy v4.0-v4.3 placeholders where non-text/wrapped messages had blank text.
            ChatDeskBridgeCacheOps.recoverInterruptedSends(raw.copy(
threads = raw.threads.map { if (it.lastText == "[UNSUPPORTED]") it.copy(lastText = "[暂不支持的旧消息]") else it },
messages = raw.messages.mapValues { (_, lines) -> lines.map { line -> if (line.text.isBlank() && !line.fromMe) line.copy(text = "[暂不支持的旧消息]") else line } }
            ))
        }
    }.getOrDefault(ChatDeskBridgeCache())

    private fun save() {
        val snapshot = cache
        val token = saveGate.next()
        scope.launch {
            synchronized(lock) {
                // Never let a slow older write replace a newer snapshot that was requested afterwards.
                if (saveGate.isLatest(token)) {
                    runCatching { file.writeText(json.encodeToString(ChatDeskBridgeCache.serializer(), snapshot)) }
                }
            }
        }
    }

    fun start() {
        if (initialized) return
        if (!chatPort.loaded) {
            state = state.copy(phase = "error", message = "自有协议桥未加载：${nativeError.ifBlank { "libchatdesk_bridge.so 缺失" }}")
            return
        }
        val ok = chatPort.init(app.filesDir.absolutePath) { type, envelope ->
            main.post { onNativeEvent(type, envelope) }
        }
        if (!ok) {
            state = state.copy(phase = "error", message = "自有协议桥初始化失败")
            return
        }
        initialized = true
        state = state.copy(phase = "starting", message = "正在启动自有 WhatsApp 协议桥…", connected = false)
        scope.launch { chatPort.connect() }
    }

    fun setActiveChat(chatJid: String?) {
        activeChatJid = chatJid
        if (chatJid != null) {
            val key = ChatDeskBridgeCacheOps.canonical(cache, chatJid)
            val pendingIds = cache.threads.firstOrNull { it.jid == key }?.unreadIds.orEmpty()
            val next = ChatDeskBridgeCacheOps.markThreadRead(cache, key)
            if (next != cache) { cache = next; save() }
            if (pendingIds.isNotEmpty()) sendReadReceipts(key, pendingIds)
        }
    }

    fun clearActiveChat(chatJid: String) {
        if (activeChatJid == chatJid) activeChatJid = null
    }

    fun saveDraft(chatJid: String, text: String) {
        val next = ChatDeskBridgeCacheOps.setDraft(cache, chatJid, text)
        if (next != cache) { cache = next; save() }
    }

    /** Explicitly verifies ONE typed number; never scans the address book. Result arrives as `contact.resolved`. */
    fun resolvePhone(requestId: String, rawPhone: String) {
        if (requestId.isBlank()) return
        contactResolution = ChatDeskContactResolution(requestId = requestId, status = "verifying")
        if (state.phase != "connected" || !initialized) {
            contactResolution = ChatDeskContactResolution(requestId = requestId, status = "offline", message = "尚未连接 WhatsApp，请先连接后再核验号码")
            return
        }
        val normalized = ChatDeskNewChatPolicy.normalizePhone(rawPhone)
        if (normalized == null) {
            contactResolution = ChatDeskContactResolution(requestId = requestId, status = "invalid", message = "请输入带国家码的手机号（7–15 位数字，不能以 0 开头），例如 +8613800000000")
            return
        }
        scope.launch {
            val dispatched = ChatDeskNativeBridge.resolvePhone(requestId, rawPhone)
            if (!dispatched) main.post {
                if (contactResolution?.requestId == requestId) {
                    contactResolution = ChatDeskContactResolution(requestId = requestId, status = "error", message = "无法发起号码核验，请确认协议桥已加载后重试")
                }
            }
        }
    }

    fun clearContactResolution() { contactResolution = null }

    /** Performs a real WhatsApp chat action; the local thread changes only after a matching ok=true result arrives. */
    fun performChatAction(chatJid: String, action: String) {
        val cleanAction = action.trim().lowercase()
        if (cleanAction !in ChatDeskActionPolicy.ACTIONS) { toast("不支持的会话操作"); return }
        if (state.phase != "connected" || !initialized) { toast("尚未连接 WhatsApp，操作未执行"); return }
        val key = ChatDeskBridgeCacheOps.canonical(cache, chatJid)
        if (pendingChatActions.values.any { it == key }) return
        val requestId = "action-${System.currentTimeMillis()}-${System.nanoTime()}"
        pendingChatActions = pendingChatActions + (requestId to key)
        scope.launch {
            val dispatched = chatPort.chatAction(requestId, key, cleanAction)
            if (!dispatched) main.post {
                if (pendingChatActions[requestId] == key) {
                    pendingChatActions = pendingChatActions - requestId
                    toast("无法执行该会话操作，请确认已连接")
                }
            }
        }
        scope.launch {
            delay(20_000L)
            main.post {
                if (pendingChatActions[requestId] == key) {
                    pendingChatActions = pendingChatActions - requestId
                    toast("等待 WhatsApp 响应超时，请稍后重试")
                }
            }
        }
    }

    private fun isPrivateBlockJid(jid: String): Boolean = jid.endsWith("@s.whatsapp.net") || jid.endsWith("@lid")

    /** Asks WhatsApp (not the local cache) whether this private conversation is currently blocked. */
    fun refreshBlockState(chatJid: String) {
        val key = ChatDeskBridgeCacheOps.canonical(cache, chatJid)
        if (!isPrivateBlockJid(key) || state.phase != "connected" || !initialized) return
        if (pendingBlockRequests.values.any { it.chatJid == key }) return
        val requestId = "block-q-${System.currentTimeMillis()}-${System.nanoTime()}"
        pendingBlockRequests = pendingBlockRequests + (requestId to PendingBlockRequest(key, "query"))
        scope.launch {
            val dispatched = chatPort.blockingState(requestId, key)
            if (!dispatched) main.post {
                if (pendingBlockRequests[requestId]?.chatJid == key) {
                    pendingBlockRequests = pendingBlockRequests - requestId
                    toast("无法查询 WhatsApp 拉黑状态")
                }
            }
        }
        scope.launch {
            delay(20_000L)
            main.post {
                if (pendingBlockRequests[requestId]?.chatJid == key && pendingBlockRequests[requestId]?.action == "query") {
                    pendingBlockRequests = pendingBlockRequests - requestId
                    toast("查询 WhatsApp 拉黑状态超时，请稍后重试")
                }
            }
        }
    }

    /** Performs real block/unblock through whatsapp-rust blocking; local state changes only after ok=true. */
    fun performBlockAction(chatJid: String, block: Boolean) {
        val key = ChatDeskBridgeCacheOps.canonical(cache, chatJid)
        if (!isPrivateBlockJid(key)) { toast("拉黑/解除拉黑仅支持 WhatsApp 私聊会话"); return }
        if (state.phase != "connected" || !initialized) { toast("尚未连接 WhatsApp，操作未执行"); return }
        if (pendingBlockRequests.values.any { it.chatJid == key }) return
        val action = if (block) "block" else "unblock"
        val requestId = "block-a-${System.currentTimeMillis()}-${System.nanoTime()}"
        pendingBlockRequests = pendingBlockRequests + (requestId to PendingBlockRequest(key, action))
        scope.launch {
            val dispatched = chatPort.blockContact(requestId, key, block)
            if (!dispatched) main.post {
                if (pendingBlockRequests[requestId]?.chatJid == key) {
                    pendingBlockRequests = pendingBlockRequests - requestId
                    toast("无法执行该操作，请确认已连接")
                }
            }
        }
        scope.launch {
            delay(20_000L)
            main.post {
                if (pendingBlockRequests[requestId]?.chatJid == key) {
                    pendingBlockRequests = pendingBlockRequests - requestId
                    toast("等待 WhatsApp 响应超时，请稍后重试")
                }
            }
        }
    }

    /** Submits a real WhatsApp push-name update; result arrives via `profile.push_name_result`. */
    fun setPushName(raw: String) {
        val name = ChatDeskProfilePolicy.pushNameInput(raw)
        if (name == null) {
            val message = ChatDeskProfilePolicy.pushNameValidationError(raw).orEmpty()
            profileUi = profileUi.copy(pushNamePending = false, pushNameMessage = message, pushNameOk = false)
            toast(message)
            return
        }
        if (state.phase != "connected" || !initialized) {
            val message = "尚未连接 WhatsApp，资料未更新"
            profileUi = profileUi.copy(pushNamePending = false, pushNameMessage = message, pushNameOk = false)
            toast(message)
            return
        }
        if (profileUi.pushNamePending) return
        val requestId = "pushname-${System.currentTimeMillis()}-${System.nanoTime()}"
        profileUi = profileUi.copy(pushNameRequestId = requestId, pushNamePending = true, pushNameMessage = "", pushNameOk = null)
        scope.launch {
            val dispatched = ChatDeskNativeBridge.setPushName(requestId, name)
            if (!dispatched) main.post {
                if (profileUi.pushNameRequestId == requestId && profileUi.pushNamePending) {
                    profileUi = profileUi.copy(pushNamePending = false, pushNameOk = false, pushNameMessage = "无法提交推送名称，请确认已连接")
                }
            }
        }
        scope.launch {
            delay(20_000L)
            main.post {
                if (profileUi.pushNameRequestId == requestId && profileUi.pushNamePending) {
                    val message = "等待 WhatsApp 响应超时；推送名称结果未确认，请稍后重试"
                    profileUi = profileUi.copy(pushNamePending = false, pushNameOk = false, pushNameMessage = message)
                    toast(message)
                }
            }
        }
    }

    /** Sets (non-blank) or clears (blank) the real WhatsApp About via permanent text status. */
    fun setAboutText(raw: String) {
        val text = ChatDeskProfilePolicy.aboutInput(raw)
        if (state.phase != "connected" || !initialized) {
            val message = "尚未连接 WhatsApp，资料未更新"
            profileUi = profileUi.copy(aboutPending = false, aboutMessage = message, aboutOk = false)
            toast(message)
            return
        }
        if (profileUi.aboutPending) return
        val requestId = "about-${System.currentTimeMillis()}-${System.nanoTime()}"
        profileUi = profileUi.copy(aboutRequestId = requestId, aboutPending = true, aboutMessage = "", aboutOk = null)
        scope.launch {
            val dispatched = ChatDeskNativeBridge.setAboutText(requestId, text)
            if (!dispatched) main.post {
                if (profileUi.aboutRequestId == requestId && profileUi.aboutPending) {
                    profileUi = profileUi.copy(aboutPending = false, aboutOk = false, aboutMessage = "无法提交个性签名，请确认已连接")
                }
            }
        }
        scope.launch {
            delay(20_000L)
            main.post {
                if (profileUi.aboutRequestId == requestId && profileUi.aboutPending) {
                    val message = "等待 WhatsApp 响应超时；个性签名结果未确认，请稍后重试"
                    profileUi = profileUi.copy(aboutPending = false, aboutOk = false, aboutMessage = message)
                    toast(message)
                }
            }
        }
    }

    /**
     * Opens the verified PN conversation, applying only the explicit PN/LID mapping returned by the verification.
     * No thread or pending message is created until the user actually sends something.
     */
    fun openVerifiedChat(resolution: ChatDeskContactResolution): String? {
        if (resolution.status != "registered" || resolution.jid.isBlank() || state.phase != "connected") return null
        if (!resolution.jid.endsWith("@s.whatsapp.net")) return null
        if (resolution.altJid.isNotBlank() && resolution.altJid.endsWith("@lid")) {
            val next = ChatDeskBridgeCacheOps.applyIdentityMappings(cache, listOf(ChatDeskBridgeEvent.JidAlias(resolution.jid, resolution.altJid)))
            if (next != cache) { cache = next; save() }
        }
        return ChatDeskBridgeCacheOps.canonical(cache, resolution.jid)
    }

    private fun sendReadReceipts(chatJid: String, ids: List<String>) {
        if (state.phase != "connected" || !initialized) return
        if (chatJid.endsWith("@g.us")) {
            val entries = ChatDeskBridgeCacheOps.readReceiptEntries(cache, chatJid, ids).take(100)
            if (entries.isEmpty()) return
            scope.launch {
                val sent = ChatDeskNativeBridge.markGroupRead(chatJid, entries)
                if (sent < entries.size) main.post { toast("部分群聊已读回执发送失败（$sent/${entries.size}）") }
            }
            return
        }
        if (chatJid == "status@broadcast") return
        val clean = ids.filter { it.isNotBlank() && !it.startsWith("local-") }.distinct().take(200)
        if (clean.isEmpty()) return
        scope.launch {
            val ok = ChatDeskNativeBridge.markRead(chatJid, clean)
            if (!ok) main.post { toast("已读回执发送失败，本机仍标记已读") }
        }
    }

    fun connect() {
        if (!initialized) { start(); return }
        state = state.copy(phase = "starting", message = "正在连接 WhatsApp…", connected = false)
        scope.launch { ChatDeskNativeBridge.connect() }
    }

    fun requestPairCode(phone: String) {
        val clean = phone.filter { it.isDigit() }
        if (clean.length < 6) { toast("请输入带国家码的手机号（只填数字）"); return }
        if (!initialized) start()
        state = state.copy(phase = "requestingCode", message = "正在请求手机号配对码…", pairCode = null, connected = false)
        scope.launch { ChatDeskNativeBridge.requestPairCode(clean) }
    }

    fun disconnect() {
        state = state.copy(phase = "disconnected", message = "已断开协议桥", connected = false, qrCode = null, pairCode = null)
        scope.launch { ChatDeskNativeBridge.disconnect() }
    }

    private fun onNativeEvent(type: String, envelope: String) {
        val event = runCatching { ChatDeskEventEnvelope.parse(type, envelope) }.getOrElse {
            state = state.copy(phase = "error", message = "事件解析失败：${it.message ?: "格式错误"}", connected = false)
            return
        }
        state = ChatDeskEventEnvelope.reduce(state, event)
        when (event) {
            is ChatDeskBridgeEvent.MessageReceived -> {
                var next = ChatDeskBridgeCacheOps.ingest(cache, event.message)
                val active = activeChatJid
                var newlyReadIds: List<String> = emptyList()
                var readChat: String? = null
                if (active != null && !event.message.fromMe) {
                    val incomingChat = ChatDeskBridgeCacheOps.canonical(next, event.message.chatJid)
                    val activeKey = ChatDeskBridgeCacheOps.canonical(next, active)
                    if (incomingChat == activeKey) {
                        newlyReadIds = listOf(event.message.id)
                        readChat = activeKey
                        next = ChatDeskBridgeCacheOps.markThreadRead(next, activeKey)
                    }
                }
                cache = next
                save()
                if (newlyReadIds.isNotEmpty() && readChat != null) sendReadReceipts(readChat, newlyReadIds)
            }
            is ChatDeskBridgeEvent.State -> {
                if (event.phase != "connected") {
                    // The connection went away: stop showing indefinite pending action/download spinners immediately.
                    pendingChatActions = emptyMap()
                    pendingBlockRequests = emptyMap()
                    if (profileUi.pushNamePending) {
                        profileUi = profileUi.copy(pushNamePending = false, pushNameOk = false, pushNameMessage = "连接已断开，推送名称结果未确认；重连后可重新提交")
                    }
                    if (profileUi.aboutPending) {
                        profileUi = profileUi.copy(aboutPending = false, aboutOk = false, aboutMessage = "连接已断开，个性签名结果未确认；重连后可重新提交")
                    }
                    mediaTasks = mediaTasks.mapValues { (_, task) ->
                        if (task.state == "DOWNLOADING") BridgeMediaTask("FAILED", "连接已断开，请重试") else task
                    }
                }
                if (event.ownJid.isNotBlank() && cache.ownJid != event.ownJid) {
                    val previousOwn = cache.ownJid
                    val next = ChatDeskBridgeCacheOps.applyOwnJid(cache, event.ownJid)
                    cache = next
                    if (previousOwn.isNotBlank() && next.ownJid != previousOwn) {
                        activeChatJid = null; contactResolution = null
                        mediaTasks = emptyMap(); mediaAvailability = emptyMap()
                        pendingChatActions = emptyMap()
                        pendingBlockRequests = emptyMap()
                        pendingPollVotes = emptySet()
                        pendingGroupActions = emptySet()
                        groupInfo = emptyMap()
                        groupList = emptyList()
                        peerInfo = emptyMap()
                        peerPresence = emptyMap()
                        chatPresence = emptyMap()
                        labels = emptyList()
                        labelMemberships = emptySet()
                        pendingLabelActions = emptySet()
                        pendingStars = emptySet()
                        whatsappPrivacy = null
                        pendingPrivacy = emptySet()
                        ephemeralByChat = emptyMap()
                        defaultEphemeralSeconds = null
                        linkPreviewsDisabled = null
                        pendingEphemeral = emptySet()
                        avatarPaths = emptyMap()
                        statusUpdates = emptyList()
                        viewedStatusIds = emptySet()
                        statusReactions = emptyMap()
                        pendingStatusViews = emptySet()
                        pendingStatusPost = false
                        statusMediaPaths = emptyMap()
                        pendingStatusMedia = emptySet()
                        profileUi = ChatDeskProfileUi()
                    }
                    save()
                }
            }
            is ChatDeskBridgeEvent.Receipt -> {
                val next = ChatDeskBridgeCacheOps.applyReceipt(cache, event.chatJid, event.ids, event.status)
                if (next != cache) { cache = next; save() }
            }
            is ChatDeskBridgeEvent.Reaction -> {
                val next = ChatDeskBridgeCacheOps.applyRemoteReaction(cache, event.chatJid, event.targetMessageId, event.emoji)
                if (next != cache) { cache = next; save() }
            }
            is ChatDeskBridgeEvent.Edited -> {
                val next = ChatDeskBridgeCacheOps.applyRemoteEdit(cache, event.chatJid, event.targetMessageId, event.newText)
                if (next != cache) { cache = next; save() }
            }
            is ChatDeskBridgeEvent.Revoked -> {
                val next = ChatDeskBridgeCacheOps.applyRemoteRevoke(cache, event.chatJid, event.targetMessageId)
                if (next != cache) { cache = next; save() }
            }
            is ChatDeskBridgeEvent.ChatHistory -> {
                val next = ChatDeskBridgeCacheOps.applyHistory(
                    cache, event.chatJid, event.name, event.archived, event.pinned, event.unreadCount,
                    event.lastTimestamp, event.messages
                )
                if (next != cache) { cache = next; save() }
            }
            is ChatDeskBridgeEvent.HistoryProgress -> {
                historyProgress = if (event.progress in 1..99) "历史同步 ${event.progress}% · ${event.syncType}" else if (event.progress >= 100) "历史同步完成" else ""
            }
            is ChatDeskBridgeEvent.ContactNames -> {
                val next = ChatDeskBridgeCacheOps.applyContactNames(cache, event.names)
                if (next != cache) { cache = next; save() }
            }
            is ChatDeskBridgeEvent.IdentityMappings -> {
                val next = ChatDeskBridgeCacheOps.applyIdentityMappings(cache, event.mappings)
                if (next != cache) { cache = next; save() }
            }
            is ChatDeskBridgeEvent.MediaDownloaded -> {
                val next = ChatDeskBridgeCacheOps.applyMediaDownloaded(cache, event.chatJid, event.messageId, event.localPath)
                if (next != cache) { cache = next; save() }
                val taskKey = ChatDeskMediaPolicy.key(ChatDeskBridgeCacheOps.canonical(cache, event.chatJid), event.messageId)
                mediaTasks = mediaTasks - taskKey
                mediaAvailability = mediaAvailability + (taskKey to true)
            }
            is ChatDeskBridgeEvent.ContactResolved -> {
                if (contactResolution == null || contactResolution?.requestId == event.resolution.requestId) {
                    contactResolution = event.resolution
                }
            }
            is ChatDeskBridgeEvent.MediaFailed -> {
                val key = ChatDeskBridgeCacheOps.canonical(cache, event.chatJid)
                val taskKey = ChatDeskMediaPolicy.key(key, event.messageId)
                val unavailable = event.reason == "unavailable"
                val message = event.message.ifBlank {
                    if (unavailable) ChatDeskMediaPolicy.unavailableMessage(event.kind) else ChatDeskMediaPolicy.defaultFailure(event.kind)
                }
                mediaTasks = mediaTasks + (taskKey to BridgeMediaTask("FAILED", message, unavailable))
                if (unavailable) mediaAvailability = mediaAvailability + (taskKey to false)
            }
            is ChatDeskBridgeEvent.ChatActionResult -> {
                val key = ChatDeskBridgeCacheOps.canonical(cache, event.chatJid)
                val pendingKey = pendingChatActions[event.requestId]
                if (pendingKey != null) {
                    pendingChatActions = pendingChatActions - event.requestId
                    if (event.ok && pendingKey == key) {
                        val next = ChatDeskBridgeCacheOps.applyChatAction(cache, key, event.action)
                        val next2 = if (event.action.lowercase() == "clear") ChatDeskBridgeCacheOps.applyChatCleared(next, key, false)
                            else if (event.action.lowercase() == "delete") ChatDeskBridgeCacheOps.applyChatCleared(next, key, true)
                            else next
                        if (next2 != cache) { cache = next2; save() }
                        toast(ChatDeskActionPolicy.successMessage(event.action))
                    } else if (!event.ok) {
                        toast(event.message.ifBlank { "WhatsApp 未确认此操作，会话状态未更改" })
                    }
                }
            }
            is ChatDeskBridgeEvent.BlockResult -> {
                val key = ChatDeskBridgeCacheOps.canonical(cache, event.chatJid)
                val pending = pendingBlockRequests[event.requestId]
                if (pending != null && pending.action != "query") {
                    pendingBlockRequests = pendingBlockRequests - event.requestId
                    if (event.ok && pending.chatJid == key) {
                        val next = ChatDeskBridgeCacheOps.applyBlockState(cache, key, event.action == "block")
                        if (next != cache) { cache = next; save() }
                        toast(if (event.action == "block") "已拉黑该 WhatsApp 会话" else "已解除拉黑")
                    } else if (!event.ok) {
                        toast(event.message.ifBlank { "WhatsApp 未确认此操作，拉黑状态未更改" })
                    }
                }
            }
            is ChatDeskBridgeEvent.BlockState -> {
                val key = ChatDeskBridgeCacheOps.canonical(cache, event.chatJid)
                val pending = pendingBlockRequests[event.requestId]
                if (pending != null && pending.action == "query") {
                    pendingBlockRequests = pendingBlockRequests - event.requestId
                    if (event.ok && pending.chatJid == key) {
                        val next = ChatDeskBridgeCacheOps.applyBlockState(cache, key, event.blocked)
                        if (next != cache) { cache = next; save() }
                    } else if (!event.ok) {
                        toast(event.message.ifBlank { "无法确认 WhatsApp 拉黑状态" })
                    }
                }
            }
            is ChatDeskBridgeEvent.PushNameResult -> {
                if (profileUi.pushNamePending && profileUi.pushNameRequestId == event.requestId) {
                    val message = ChatDeskProfilePolicy.pushNameResultMessage(event.ok, event.syncPending, event.message)
                    profileUi = profileUi.copy(pushNamePending = false, pushNameOk = event.ok, pushNameMessage = message)
                    toast(message)
                }
            }
            is ChatDeskBridgeEvent.AboutResult -> {
                if (profileUi.aboutPending && profileUi.aboutRequestId == event.requestId) {
                    val message = ChatDeskProfilePolicy.aboutResultMessage(event.ok, event.cleared, event.message)
                    profileUi = profileUi.copy(aboutPending = false, aboutOk = event.ok, aboutMessage = message)
                    toast(message)
                }
            }
            is ChatDeskBridgeEvent.ChatLocked -> {
                val next = ChatDeskBridgeCacheOps.applyChatAction(cache, event.chatJid, if (event.locked) "lock" else "unlock")
                if (next != cache) { cache = next; save() }
            }
            is ChatDeskBridgeEvent.ReportResult -> {
                toast(event.message.ifBlank { if (event.ok) "已向 WhatsApp 提交举报" else "举报未确认" })
            }
            is ChatDeskBridgeEvent.ContactActionResult -> {
                if (event.action == "save") {
                    toast(event.message.ifBlank { if (event.ok) "已保存到 WhatsApp 联系人" else "WhatsApp 未确认保存联系人" })
                }
            }
            is ChatDeskBridgeEvent.PollUpdated -> {
                val key = ChatDeskBridgeCacheOps.canonical(cache, event.chatJid)
                val line = cache.messages[key].orEmpty().firstOrNull { it.id == event.messageId }
                if (line != null) {
                    val counts = line.pollOptions.map { name -> event.options.firstOrNull { it.name == name }?.votes ?: 0 }
                    val next = ChatDeskBridgeCacheOps.applyPollUpdated(cache, key, event.messageId, counts, event.myVotes)
                    if (next != cache) { cache = next; save() }
                }
            }
            is ChatDeskBridgeEvent.PollVoteResult -> {
                val key = ChatDeskBridgeCacheOps.canonical(cache, event.chatJid)
                pendingPollVotes = pendingPollVotes - "$key|${event.messageId}"
                if (event.ok) {
                    val line = cache.messages[key].orEmpty().firstOrNull { it.id == event.messageId }
                    if (line != null) {
                        val next = ChatDeskBridgeCacheOps.applyPollUpdated(cache, key, event.messageId, line.pollVoteCounts, event.myVotes)
                        if (next != cache) { cache = next; save() }
                    }
                    toast(event.message.ifBlank { "已提交投票" })
                } else {
                    toast(event.message.ifBlank { "WhatsApp 未确认投票" })
                }
            }
            is ChatDeskBridgeEvent.GroupInfoResult -> {
                if (event.ok && event.group != null) {
                    val key = ChatDeskBridgeCacheOps.canonical(cache, event.groupJid)
                    groupInfo = groupInfo + (key to event.group)
                } else if (!event.ok) {
                    toast(event.message.ifBlank { "无法读取群资料" })
                }
            }
            is ChatDeskBridgeEvent.GroupListResult -> {
                if (event.ok) groupList = event.groups else toast(event.message.ifBlank { "无法读取群列表" })
            }
            is ChatDeskBridgeEvent.GroupActionResult -> {
                if (event.action.equals("create", ignoreCase = true)) {
                    pendingGroupActions = pendingGroupActions - "create"
                } else if (event.groupJid.isNotBlank()) {
                    val key = ChatDeskBridgeCacheOps.canonical(cache, event.groupJid)
                    pendingGroupActions = pendingGroupActions - "$key|${event.action.lowercase()}"
                }
                toast(event.message.ifBlank { if (event.ok) "WhatsApp 已确认群组操作" else "WhatsApp 未确认群组操作" })
                if (event.ok && event.groupJid.isNotBlank() && !event.action.equals("leave", ignoreCase = true)) {
                    refreshGroupInfo(event.groupJid)
                }
            }
            is ChatDeskBridgeEvent.GroupChanged -> {
                if (event.groupJid.isNotBlank()) refreshGroupInfo(event.groupJid)
            }
            is ChatDeskBridgeEvent.PeerInfoResult -> {
                if (event.ok && event.info != null) {
                    val key = ChatDeskBridgeCacheOps.canonical(cache, event.jid)
                    peerInfo = peerInfo + (key to event.info)
                } else if (!event.ok) {
                    toast(event.message.ifBlank { "无法读取联系人资料" })
                }
            }
            is ChatDeskBridgeEvent.PeerPresence -> {
                val key = ChatDeskBridgeCacheOps.canonical(cache, event.jid)
                peerPresence = peerPresence + (key to ChatDeskPeerPresence(key, event.status, event.lastSeen))
            }
            is ChatDeskBridgeEvent.ChatPresence -> {
                val key = ChatDeskBridgeCacheOps.canonical(cache, event.chatJid)
                val sender = ChatDeskBridgeCacheOps.canonical(cache, event.senderJid)
                chatPresence = chatPresence + ("$key|$sender" to ChatDeskChatPresence(key, sender, event.state))
            }
            is ChatDeskBridgeEvent.PeerAboutUpdated -> {
                val key = ChatDeskBridgeCacheOps.canonical(cache, event.jid)
                val old = peerInfo[key]
                peerInfo = peerInfo + (key to (old?.copy(about = event.about) ?: ChatDeskPeerInfo(key, about = event.about)))
            }
            is ChatDeskBridgeEvent.PeerPictureChanged -> {
                val key = ChatDeskBridgeCacheOps.canonical(cache, event.jid)
                val old = peerInfo[key] ?: ChatDeskPeerInfo(key)
                peerInfo = peerInfo + (key to old.copy(pictureId = if (event.removed) "" else event.pictureId))
            }
            is ChatDeskBridgeEvent.LabelsResult -> {
                if (event.ok) {
                    labels = event.labels
                    labelMemberships = event.memberships.map { "${it.labelId}|${ChatDeskBridgeCacheOps.canonical(cache, it.chatJid)}" }.toSet()
                } else {
                    toast(event.message.ifBlank { "无法读取 WhatsApp 列表" })
                }
            }
            is ChatDeskBridgeEvent.LabelActionResult -> {
                pendingLabelActions = pendingLabelActions - "${event.action}|${event.labelId}|${event.chatJid}"
                toast(event.message.ifBlank { if (event.ok) "列表已更新" else "WhatsApp 未确认列表操作" })
                if (event.ok) refreshLabels()
            }
            is ChatDeskBridgeEvent.LabelsChanged -> refreshLabels()
            is ChatDeskBridgeEvent.StarResult -> {
                val key = ChatDeskBridgeCacheOps.canonical(cache, event.chatJid)
                pendingStars = pendingStars - "$key|${event.messageId}"
                if (event.ok) {
                    val next = ChatDeskBridgeCacheOps.applyStarred(cache, key, event.messageId, event.starred)
                    if (next != cache) { cache = next; save() }
                    toast(event.message.ifBlank { if (event.starred) "已标星" else "已取消标星" })
                } else {
                    toast(event.message.ifBlank { "WhatsApp 未确认标星" })
                }
            }
            is ChatDeskBridgeEvent.StarUpdated -> {
                val next = ChatDeskBridgeCacheOps.applyStarred(cache, event.chatJid, event.messageId, event.starred)
                if (next != cache) { cache = next; save() }
            }
            is ChatDeskBridgeEvent.PrivacyResult -> {
                if (event.ok && event.privacy != null) {
                    whatsappPrivacy = event.privacy
                } else if (!event.ok) {
                    toast(event.message.ifBlank { "无法读取 WhatsApp 隐私设置" })
                }
            }
            is ChatDeskBridgeEvent.PrivacySetResult -> {
                pendingPrivacy = pendingPrivacy - event.category
                toast(event.message.ifBlank { if (event.ok) "WhatsApp 已确认隐私设置" else "WhatsApp 未确认隐私设置" })
                if (event.ok) refreshPrivacy()
            }
            is ChatDeskBridgeEvent.EphemeralResult -> {
                val key = ChatDeskBridgeCacheOps.canonical(cache, event.chatJid)
                pendingEphemeral = pendingEphemeral - key
                if (event.ok) ephemeralByChat = ephemeralByChat + (key to event.seconds)
                toast(event.message.ifBlank { if (event.ok) "WhatsApp 已确认消失消息设置" else "WhatsApp 未确认消失消息设置" })
            }
            is ChatDeskBridgeEvent.EphemeralDefaultResult -> {
                pendingEphemeral = pendingEphemeral - DEFAULT_EPHEMERAL_KEY
                if (event.ok) defaultEphemeralSeconds = event.seconds
                toast(event.message.ifBlank { if (event.ok) "WhatsApp 已确认默认消失消息" else "WhatsApp 未确认默认消失消息" })
            }
            is ChatDeskBridgeEvent.LinkPreviewsResult -> {
                pendingEphemeral = pendingEphemeral - LINK_PREVIEWS_KEY
                if (event.ok) linkPreviewsDisabled = event.disabled
                toast(event.message.ifBlank { if (event.ok) "WhatsApp 已确认链接预览设置" else "WhatsApp 未确认链接预览设置" })
            }
            is ChatDeskBridgeEvent.AvatarResult -> {
                if (event.ok) {
                    if (event.status == "found" && event.url.isNotBlank()) {
                        val key = ChatDeskBridgeCacheOps.canonical(cache, event.jid)
                        val old = peerInfo[key]
                        if (old != null && event.pictureId.isNotBlank()) peerInfo = peerInfo + (key to old.copy(pictureId = event.pictureId))
                        downloadAvatar(key, event.url)
                    }
                } else {
                    toast(event.message.ifBlank { "无法读取 WhatsApp 头像" })
                }
            }
            is ChatDeskBridgeEvent.StatusReceived -> {
                val incoming = event.status
                if (incoming.id.isNotBlank() && incoming.senderJid.isNotBlank() && statusUpdates.none { it.id == incoming.id }) {
                    statusUpdates = (statusUpdates + incoming).sortedByDescending { it.timestamp }.take(100)
                }
            }
            is ChatDeskBridgeEvent.StatusViewResult -> {
                pendingStatusViews = pendingStatusViews - event.messageId
                if (event.ok) {
                    viewedStatusIds = viewedStatusIds + event.messageId
                } else {
                    toast(event.message.ifBlank { "WhatsApp 未确认状态已看" })
                }
            }
            is ChatDeskBridgeEvent.StatusSent -> {
                pendingStatusPost = false
                if (event.ok) {
                    val own = cache.ownJid
                    val mine = ChatDeskStatusUpdate(
                        id = event.id.ifBlank { "status-local-${System.currentTimeMillis()}" },
                        senderJid = own,
                        senderName = "我",
                        timestamp = System.currentTimeMillis(),
                        text = event.text,
                        msgType = "TEXT"
                    )
                    statusUpdates = (listOf(mine) + statusUpdates).distinctBy { it.id }.take(100)
                    toast(event.message.ifBlank { "WhatsApp 已确认发布状态" })
                } else {
                    toast(event.message.ifBlank { "WhatsApp 未确认状态发布" })
                }
            }
            is ChatDeskBridgeEvent.Failure -> toast(event.message)
            else -> Unit
        }
    }

    /** Submits a real WhatsApp spam report for the latest inbound message of this chat. */
    fun reportSpam(chatJid: String, flow: String = "MessageMenu") {
        if (state.phase != "connected" || !initialized) { toast("尚未连接 WhatsApp，举报未提交"); return }
        val key = ChatDeskBridgeCacheOps.canonical(cache, chatJid)
        val target = cache.messages[key].orEmpty().lastOrNull {
            !it.fromMe && !it.deleted && !it.id.startsWith("local-")
        }
        if (target == null) { toast("没有可举报的对方消息"); return }
        val requestId = "report-${System.currentTimeMillis()}-${System.nanoTime()}"
        scope.launch {
            val sender = target.senderJid.ifBlank { if (key.endsWith("@g.us")) "" else key }
            val dispatched = chatPort.reportSpam(requestId, key, target.id, sender, target.timestamp, flow)
            if (!dispatched) main.post { toast("无法提交举报，请确认已连接") }
        }
    }

    /** Saves a phone-number chat as a WhatsApp app-state contact; LID-only targets need a PN mapping first. */
    fun saveContact(chatJid: String) {
        if (state.phase != "connected" || !initialized) { toast("尚未连接 WhatsApp，联系人未保存"); return }
        val key = ChatDeskBridgeCacheOps.canonical(cache, chatJid)
        if (!key.endsWith("@s.whatsapp.net")) {
            toast("只能保存电话号码联系人；LID 需等待号码映射")
            return
        }
        val fullName = threadName(key).ifBlank { key.substringBefore('@') }.trim()
        if (fullName.isEmpty()) { toast("联系人名称为空，未保存"); return }
        val firstName = fullName.substringBefore(' ').trim().ifBlank { fullName }
        val requestId = "save-contact-${System.currentTimeMillis()}-${System.nanoTime()}"
        scope.launch {
            val dispatched = chatPort.saveContact(requestId, key, fullName, firstName)
            if (!dispatched) main.post { toast("无法保存联系人，请确认已连接") }
        }
    }

    /** Casts a real vote for a stored WhatsApp poll. The selected options must match the poll definition. */
    fun votePoll(chatJid: String, messageId: String, selected: List<String>) {
        if (state.phase != "connected" || !initialized) { toast("尚未连接 WhatsApp，投票未提交"); return }
        val key = ChatDeskBridgeCacheOps.canonical(cache, chatJid)
        val clean = selected.map { it.trim() }.filter { it.isNotEmpty() }.distinct()
        if (clean.isEmpty()) { toast("请选择至少一个投票选项"); return }
        val voteKey = "$key|$messageId"
        if (voteKey in pendingPollVotes) return
        val requestId = "poll-${System.currentTimeMillis()}-${System.nanoTime()}"
        pendingPollVotes = pendingPollVotes + voteKey
        scope.launch {
            val dispatched = chatPort.votePoll(requestId, key, messageId, clean.joinToString("\n"))
            if (!dispatched) main.post {
                if (voteKey in pendingPollVotes) {
                    pendingPollVotes = pendingPollVotes - voteKey
                    toast("无法提交投票，请确认已连接")
                }
            }
        }
        scope.launch {
            delay(20_000L)
            main.post {
                if (voteKey in pendingPollVotes) {
                    pendingPollVotes = pendingPollVotes - voteKey
                    toast("等待 WhatsApp 确认投票超时，请稍后重试")
                }
            }
        }
    }

    fun refreshGroupInfo(groupJid: String) {
        if (state.phase != "connected" || !initialized) return
        val key = ChatDeskBridgeCacheOps.canonical(cache, groupJid)
        val requestId = "group-info-${System.currentTimeMillis()}-${System.nanoTime()}"
        scope.launch {
            val dispatched = chatPort.groupInfo(requestId, key)
            if (!dispatched) main.post { toast("无法读取群资料，请确认已连接") }
        }
    }

    fun refreshGroupList() {
        if (state.phase != "connected" || !initialized) { toast("尚未连接 WhatsApp，群列表未读取"); return }
        val requestId = "group-list-${System.currentTimeMillis()}-${System.nanoTime()}"
        scope.launch {
            val dispatched = chatPort.groupList(requestId)
            if (!dispatched) main.post { toast("无法读取群列表，请确认已连接") }
        }
    }

    fun createGroup(subject: String, participantsText: String) {
        if (state.phase != "connected" || !initialized) { toast("尚未连接 WhatsApp，群组未创建"); return }
        val name = subject.trim()
        if (name.isEmpty()) { toast("请填写群名称"); return }
        if (participantsText.isBlank()) { toast("请填写至少一个参与者"); return }
        if ("create" in pendingGroupActions) return
        pendingGroupActions = pendingGroupActions + "create"
        val requestId = "group-create-${System.currentTimeMillis()}-${System.nanoTime()}"
        scope.launch {
            val dispatched = chatPort.createGroup(requestId, name, participantsText.trim())
            if (!dispatched) main.post {
                if ("create" in pendingGroupActions) {
                    pendingGroupActions = pendingGroupActions - "create"
                    toast("群组未创建，请确认已连接")
                }
            }
        }
        scope.launch {
            delay(20_000L)
            main.post {
                if ("create" in pendingGroupActions) {
                    pendingGroupActions = pendingGroupActions - "create"
                    toast("等待 WhatsApp 创建群组超时，请稍后重试")
                }
            }
        }
    }

    fun performGroupAction(groupJid: String, action: String, payload: String = "") {
        if (state.phase != "connected" || !initialized) { toast("尚未连接 WhatsApp，群组操作未执行"); return }
        val key = ChatDeskBridgeCacheOps.canonical(cache, groupJid)
        val clean = action.trim().lowercase()
        val pendingKey = "$key|$clean"
        if (pendingKey in pendingGroupActions) return
        pendingGroupActions = pendingGroupActions + pendingKey
        val requestId = "group-action-${System.currentTimeMillis()}-${System.nanoTime()}"
        scope.launch {
            val dispatched = chatPort.groupAction(requestId, key, clean, payload)
            if (!dispatched) main.post {
                if (pendingKey in pendingGroupActions) {
                    pendingGroupActions = pendingGroupActions - pendingKey
                    toast("无法执行群组操作，请确认已连接")
                }
            }
        }
        scope.launch {
            delay(20_000L)
            main.post {
                if (pendingKey in pendingGroupActions) {
                    pendingGroupActions = pendingGroupActions - pendingKey
                    toast("等待 WhatsApp 群组操作超时，请稍后重试")
                }
            }
        }
    }

    fun fetchPeerInfo(jid: String) {
        if (state.phase != "connected" || !initialized) return
        val key = ChatDeskBridgeCacheOps.canonical(cache, jid)
        val requestId = "peer-info-${System.currentTimeMillis()}-${System.nanoTime()}"
        scope.launch {
            val dispatched = chatPort.fetchPeerInfo(requestId, key)
            if (!dispatched) main.post { toast("无法读取联系人资料，请确认已连接") }
        }
    }

    fun subscribePresence(jid: String) {
        if (state.phase != "connected" || !initialized) return
        val key = ChatDeskBridgeCacheOps.canonical(cache, jid)
        scope.launch { chatPort.subscribePresence(key) }
    }

    fun sendChatState(chatJid: String, activity: String) {
        if (state.phase != "connected" || !initialized) return
        val key = ChatDeskBridgeCacheOps.canonical(cache, chatJid)
        scope.launch { chatPort.sendChatState(key, activity) }
    }

    fun refreshLabels() {
        if (state.phase != "connected" || !initialized) return
        val requestId = "labels-view-${System.currentTimeMillis()}-${System.nanoTime()}"
        scope.launch {
            val dispatched = chatPort.labelsView(requestId)
            if (!dispatched) main.post { toast("无法读取 WhatsApp 列表，请确认已连接") }
        }
    }

    fun labelAction(action: String, labelId: String, chatJid: String = "", name: String = "") {
        if (state.phase != "connected" || !initialized) { toast("尚未连接 WhatsApp，列表未更新"); return }
        val clean = action.trim().lowercase()
        val key = "$clean|$labelId|$chatJid"
        if (key in pendingLabelActions) return
        pendingLabelActions = pendingLabelActions + key
        val requestId = "label-action-${System.currentTimeMillis()}-${System.nanoTime()}"
        scope.launch {
            val dispatched = chatPort.labelAction(requestId, clean, labelId, chatJid, name)
            if (!dispatched) main.post {
                if (key in pendingLabelActions) {
                    pendingLabelActions = pendingLabelActions - key
                    toast("无法执行列表操作，请确认已连接")
                }
            }
        }
        scope.launch {
            delay(20_000L)
            main.post {
                if (key in pendingLabelActions) {
                    pendingLabelActions = pendingLabelActions - key
                    toast("等待 WhatsApp 列表操作超时，请稍后重试")
                }
            }
        }
    }

    /** Real local note (not a WhatsApp data write); saved in the bridge local cache on this device. */
    fun setLocalNote(chatJid: String, text: String) {
        val next = ChatDeskBridgeCacheOps.setLocalNote(cache, chatJid, text)
        if (next != cache) { cache = next; save() }
    }

    /** Real local per-chat media visibility preference; hides only previews on this device. */
    fun setMediaHidden(chatJid: String, hidden: Boolean) {
        val next = ChatDeskBridgeCacheOps.setMediaHidden(cache, chatJid, hidden)
        if (next != cache) { cache = next; save() }
    }

    /** Stars/unstars one real WhatsApp message; local state changes only after a matching result. */
    fun setStarred(chatJid: String, line: ChatDeskLine, starred: Boolean) {
        if (state.phase != "connected" || !initialized) { toast("尚未连接 WhatsApp，标星未提交"); return }
        if (line.id.startsWith("local-")) { toast("本机记录不支持 WhatsApp 标星"); return }
        val key = ChatDeskBridgeCacheOps.canonical(cache, chatJid)
        val pendingKey = "$key|${line.id}"
        if (pendingKey in pendingStars) return
        pendingStars = pendingStars + pendingKey
        val requestId = "star-${System.currentTimeMillis()}-${System.nanoTime()}"
        scope.launch {
            val dispatched = chatPort.starMessage(requestId, key, line.id, line.fromMe, line.senderJid, starred)
            if (!dispatched) main.post {
                if (pendingKey in pendingStars) {
                    pendingStars = pendingStars - pendingKey
                    toast("无法执行标星，请确认已连接")
                }
            }
        }
        scope.launch {
            delay(20_000L)
            main.post {
                if (pendingKey in pendingStars) {
                    pendingStars = pendingStars - pendingKey
                    toast("等待 WhatsApp 确认标星超时，请稍后重试")
                }
            }
        }
    }

    /** Reads the real WhatsApp account privacy settings (read receipts, online, last seen, profile, status, groups). */
    fun refreshPrivacy() {
        if (state.phase != "connected" || !initialized) return
        val requestId = "privacy-fetch-${System.currentTimeMillis()}-${System.nanoTime()}"
        scope.launch {
            val dispatched = chatPort.fetchPrivacy(requestId)
            if (!dispatched) main.post { toast("无法读取 WhatsApp 隐私设置，请确认已连接") }
        }
    }

    /** Writes a real WhatsApp privacy setting; state changes only after the matching server result. */
    fun setPrivacy(category: String, value: String) {
        if (state.phase != "connected" || !initialized) { toast("尚未连接 WhatsApp，隐私设置未提交"); return }
        val cleanCat = category.trim().lowercase()
        val cleanVal = value.trim().lowercase()
        if (cleanCat.isBlank() || cleanVal.isBlank()) return
        if (cleanCat in pendingPrivacy) return
        pendingPrivacy = pendingPrivacy + cleanCat
        val requestId = "privacy-set-${System.currentTimeMillis()}-${System.nanoTime()}"
        scope.launch {
            val dispatched = chatPort.setPrivacy(requestId, cleanCat, cleanVal)
            if (!dispatched) main.post {
                if (cleanCat in pendingPrivacy) {
                    pendingPrivacy = pendingPrivacy - cleanCat
                    toast("无法提交 WhatsApp 隐私设置，请确认已连接")
                }
            }
        }
        scope.launch {
            delay(20_000L)
            main.post {
                if (cleanCat in pendingPrivacy) {
                    pendingPrivacy = pendingPrivacy - cleanCat
                    toast("等待 WhatsApp 确认隐私设置超时，请稍后重试")
                }
            }
        }
    }

    /** Sets the disappearing-message timer for a 1:1 chat or group (0 disables). */
    fun setEphemeral(chatJid: String, seconds: Int) {
        if (state.phase != "connected" || !initialized) { toast("尚未连接 WhatsApp，消失消息未设置"); return }
        val key = ChatDeskBridgeCacheOps.canonical(cache, chatJid)
        if (key in pendingEphemeral) return
        pendingEphemeral = pendingEphemeral + key
        val requestId = "ephemeral-${System.currentTimeMillis()}-${System.nanoTime()}"
        scope.launch {
            val dispatched = chatPort.setEphemeral(requestId, key, seconds)
            if (!dispatched) main.post {
                if (key in pendingEphemeral) {
                    pendingEphemeral = pendingEphemeral - key
                    toast("无法设置消失消息，请确认已连接")
                }
            }
        }
        scope.launch {
            delay(20_000L)
            main.post {
                if (key in pendingEphemeral) {
                    pendingEphemeral = pendingEphemeral - key
                    toast("等待 WhatsApp 确认消失消息超时，请稍后重试")
                }
            }
        }
    }

    /** Sets WhatsApp's account default disappearing timer for new chats (0 disables). */
    fun setDefaultEphemeral(seconds: Int) {
        if (state.phase != "connected" || !initialized) { toast("尚未连接 WhatsApp，默认消失消息未设置"); return }
        if (DEFAULT_EPHEMERAL_KEY in pendingEphemeral) return
        pendingEphemeral = pendingEphemeral + DEFAULT_EPHEMERAL_KEY
        val requestId = "ephemeral-default-${System.currentTimeMillis()}-${System.nanoTime()}"
        scope.launch {
            val dispatched = chatPort.setDefaultEphemeral(requestId, seconds)
            if (!dispatched) main.post {
                if (DEFAULT_EPHEMERAL_KEY in pendingEphemeral) {
                    pendingEphemeral = pendingEphemeral - DEFAULT_EPHEMERAL_KEY
                    toast("无法设置默认消失消息，请确认已连接")
                }
            }
        }
        scope.launch {
            delay(20_000L)
            main.post {
                if (DEFAULT_EPHEMERAL_KEY in pendingEphemeral) {
                    pendingEphemeral = pendingEphemeral - DEFAULT_EPHEMERAL_KEY
                    toast("等待 WhatsApp 确认默认消失消息超时，请稍后重试")
                }
            }
        }
    }

    /** Turns WhatsApp link previews off/on via the app-state setting (no getter exists upstream). */
    fun setLinkPreviewsDisabled(disabled: Boolean) {
        if (state.phase != "connected" || !initialized) { toast("尚未连接 WhatsApp，链接预览设置未提交"); return }
        if (LINK_PREVIEWS_KEY in pendingEphemeral) return
        pendingEphemeral = pendingEphemeral + LINK_PREVIEWS_KEY
        val requestId = "link-previews-${System.currentTimeMillis()}-${System.nanoTime()}"
        scope.launch {
            val dispatched = chatPort.setLinkPreviews(requestId, disabled)
            if (!dispatched) main.post {
                if (LINK_PREVIEWS_KEY in pendingEphemeral) {
                    pendingEphemeral = pendingEphemeral - LINK_PREVIEWS_KEY
                    toast("无法提交链接预览设置，请确认已连接")
                }
            }
        }
        scope.launch {
            delay(20_000L)
            main.post {
                if (LINK_PREVIEWS_KEY in pendingEphemeral) {
                    pendingEphemeral = pendingEphemeral - LINK_PREVIEWS_KEY
                    toast("等待 WhatsApp 确认链接预览设置超时，请稍后重试")
                }
            }
        }
    }

    /** Reads the real WhatsApp profile picture URL for a contact/group. */
    fun fetchAvatar(jid: String) {
        if (state.phase != "connected" || !initialized) return
        val key = ChatDeskBridgeCacheOps.canonical(cache, jid)
        val requestId = "avatar-${System.currentTimeMillis()}-${System.nanoTime()}"
        scope.launch {
            val dispatched = chatPort.fetchAvatar(requestId, key)
            if (!dispatched) main.post { toast("无法读取 WhatsApp 头像，请确认已连接") }
        }
    }

    private fun downloadAvatar(key: String, url: String) {
        scope.launch {
            val path = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                runCatching {
                    val conn = java.net.URL(url).openConnection() as java.net.HttpURLConnection
                    conn.connectTimeout = 15000
                    conn.readTimeout = 20000
                    conn.instanceFollowRedirects = true
                    try {
                        if (conn.responseCode !in 200..299) return@runCatching null
                        val bytes = conn.inputStream.use { it.readBytes() }
                        if (bytes.isEmpty()) return@runCatching null
                        val dir = File(app.filesDir, "avatars")
                        if (!dir.exists()) dir.mkdirs()
                        val file = java.io.File(dir, "${Integer.toHexString(key.hashCode())}-${System.currentTimeMillis()}.jpg")
                        file.writeBytes(bytes)
                        file.absolutePath
                    } finally { conn.disconnect() }
                }.getOrNull()
            }
            main.post {
                if (path != null) {
                    avatarPaths = avatarPaths + (key to path)
                } else {
                    toast("头像下载失败，保留占位显示")
                }
            }
        }
    }

    /** Sends a WhatsApp read/played receipt for one received status and records viewed only after success. */
    fun markStatusViewed(status: ChatDeskStatusUpdate) {
        if (state.phase != "connected" || !initialized) { toast("尚未连接 WhatsApp，状态已看未发送"); return }
        if (status.id.isBlank() || status.senderJid.isBlank()) return
        if (status.id in viewedStatusIds || status.id in pendingStatusViews) return
        pendingStatusViews = pendingStatusViews + status.id
        val requestId = "status-view-${System.currentTimeMillis()}-${System.nanoTime()}"
        scope.launch {
            val dispatched = chatPort.markStatusViewed(requestId, status.id, status.senderJid)
            if (!dispatched) main.post {
                if (status.id in pendingStatusViews) {
                    pendingStatusViews = pendingStatusViews - status.id
                    toast("无法发送状态已看回执，请确认已连接")
                }
            }
        }
    }

    /** Reacts to a status; the bridge uses status@broadcast with the author as participant. */
    fun reactStatus(status: ChatDeskStatusUpdate, emoji: String) {
        if (state.phase != "connected" || !initialized) { toast("尚未连接 WhatsApp，无法回应状态"); return }
        if (status.id.isBlank() || status.senderJid.isBlank() || emoji.isBlank()) return
        scope.launch {
            val ok = runCatching { chatPort.sendStatusReaction(status.senderJid, status.id, emoji) }.getOrDefault(false)
            main.post {
                if (ok) {
                    statusReactions = statusReactions + (status.id to emoji)
                    toast("已发送状态表情回应")
                } else {
                    toast("状态表情回应发送失败")
                }
            }
        }
    }

    /** Replies to a status as a normal WhatsApp DM to its author (does not quote the status). */
    fun replyToStatus(status: ChatDeskStatusUpdate, text: String): Boolean {
        if (text.isBlank() || status.senderJid.isBlank()) return false
        return sendText(status.senderJid, text)
    }

    /**
     * Posts a real WhatsApp text status to an explicit recipient list chosen by the user.
     * The SDK does not compute recipients from status privacy settings, so this never guesses all contacts.
     */
    fun publishStatusText(text: String, backgroundArgb: Long, recipients: List<String>): Boolean {
        val body = text.trim()
        if (body.isEmpty()) { toast("请填写状态文字"); return false }
        if (recipients.isEmpty()) { toast("请至少选择一个状态接收联系人"); return false }
        if (state.phase != "connected" || !initialized) { toast("尚未连接 WhatsApp，状态未发布"); return false }
        if (pendingStatusPost) { toast("正在等待 WhatsApp 确认上一条状态"); return false }
        pendingStatusPost = true
        val requestId = "status-send-${System.currentTimeMillis()}-${System.nanoTime()}"
        val recipientsText = recipients.distinct().joinToString(",")
        scope.launch {
            val dispatched = chatPort.sendStatusText(requestId, body, backgroundArgb, recipientsText)
            if (!dispatched) main.post {
                if (pendingStatusPost) {
                    pendingStatusPost = false
                    toast("无法发布状态，请确认已连接")
                }
            }
        }
        return true
    }

    /** Downloads media attached to a received WhatsApp status using the cached status message. */
    fun downloadStatusMedia(status: ChatDeskStatusUpdate) {
        val type = status.msgType.uppercase()
        if (type !in ChatDeskMediaPolicy.TYPES) { toast("这种状态类型暂不支持下载媒体"); return }
        if (status.id.isBlank()) return
        if (statusMediaPaths[status.id]?.let { File(it).isFile } == true) return
        if (status.id in pendingStatusMedia) return
        if (state.phase != "connected" || !initialized) { toast("尚未连接 WhatsApp，无法下载状态媒体"); return }
        val owner = cache.ownJid
        pendingStatusMedia = pendingStatusMedia + status.id
        val dir = File(app.filesDir, "chatdesk_media").apply { mkdirs() }
        val stamp = System.currentTimeMillis()
        val out = when (type) {
            "IMAGE" -> File(dir, "status_${status.id.hashCode()}_$stamp.jpg")
            "VIDEO" -> File(dir, "status_${status.id.hashCode()}_$stamp.mp4")
            "AUDIO" -> File(dir, "status_${status.id.hashCode()}_$stamp.ogg")
            "STICKER" -> File(dir, "status_${status.id.hashCode()}_$stamp.webp")
            else -> File(dir, "status_${status.id.hashCode()}_$stamp.bin")
        }
        scope.launch {
            if (cache.ownJid != owner) return@launch
            val ok = runCatching { chatPort.download("status@broadcast", status.id, type, out.absolutePath) }.getOrDefault(false)
            main.post {
                if (cache.ownJid != owner) { out.delete(); return@post }
                pendingStatusMedia = pendingStatusMedia - status.id
                if (ok && out.isFile && out.length() > 0L) {
                    statusMediaPaths = statusMediaPaths + (status.id to out.absolutePath)
                    toast("状态媒体已下载到本机")
                } else {
                    out.delete()
                    toast("状态媒体下载失败")
                }
            }
        }
    }

    fun sendText(chatJid: String, raw: String): Boolean {
        val text = raw.trim()
        if (text.isEmpty()) return false
        if (state.phase != "connected" || !initialized) { toast("尚未连接 WhatsApp，消息未发送"); return false }
        val now = System.currentTimeMillis()
        val owner = cache.ownJid
        val target = ChatDeskBridgeCacheOps.canonical(cache, chatJid)
        val localId = "local-${java.util.UUID.randomUUID()}"
        cache = ChatDeskBridgeCacheOps.appendPending(cache, target, text, localId, now)
        save()
        scope.launch {
            if (cache.ownJid != owner) return@launch
            val serverId = runCatching { chatPort.sendText(target, text) }.getOrNull()
            main.post {
                if (cache.ownJid != owner) return@post
                cache = if (serverId.isNullOrBlank()) ChatDeskBridgeCacheOps.mark(cache, target, localId, "FAILED", failure = "原生发送失败")
                else ChatDeskBridgeCacheOps.mark(cache, target, localId, "SENT", serverId = serverId)
                save()
            }
        }
        return true
    }

    /** Sends a text message quoting a stored recent message via WhatsApp ContextInfo. */
    fun sendTextQuoted(chatJid: String, raw: String, quotedId: String): Boolean {
        val text = raw.trim()
        if (text.isEmpty() || quotedId.isBlank()) return false
        if (state.phase != "connected" || !initialized) { toast("尚未连接 WhatsApp，消息未发送"); return false }
        val now = System.currentTimeMillis()
        val owner = cache.ownJid
        val target = ChatDeskBridgeCacheOps.canonical(cache, chatJid)
        val localId = "local-${java.util.UUID.randomUUID()}"
        val quotedText = cache.messages[target].orEmpty().firstOrNull { it.id == quotedId }?.text.orEmpty().ifBlank { "[消息]" }.take(120)
        cache = ChatDeskBridgeCacheOps.appendPendingQuoted(cache, target, text, localId, now, quotedId, quotedText)
        save()
        scope.launch {
            if (cache.ownJid != owner) return@launch
            val serverId = runCatching { chatPort.sendTextQuoted(target, text, quotedId) }.getOrNull()
            main.post {
                if (cache.ownJid != owner) return@post
                cache = if (serverId.isNullOrBlank()) ChatDeskBridgeCacheOps.mark(cache, target, localId, "FAILED", failure = "引用回复发送失败")
                else ChatDeskBridgeCacheOps.mark(cache, target, localId, "SENT", serverId = serverId)
                save()
            }
        }
        return true
    }

    fun sendImage(chatJid: String, filePath: String, caption: String, mimeType: String): Boolean {
        if (state.phase != "connected" || !initialized) { toast("尚未连接 WhatsApp，图片未发送"); return false }
        val file = java.io.File(filePath)
        if (!file.isFile || file.length() <= 0L) { toast("无法读取要发送的图片"); return false }
        val now = System.currentTimeMillis()
        val owner = cache.ownJid
        val target = ChatDeskBridgeCacheOps.canonical(cache, chatJid)
        val localId = "local-img-${java.util.UUID.randomUUID()}"
        val mime = mimeType.ifBlank { "image/jpeg" }
        cache = ChatDeskBridgeCacheOps.appendPendingImage(cache, target, localId, filePath, caption, now)
        save()
        scope.launch {
            if (cache.ownJid != owner) return@launch
            val serverId = runCatching { chatPort.send(target, OutboundContent.Image(filePath, caption.trim(), mime)) }.getOrNull()
            main.post {
                if (cache.ownJid != owner) return@post
                cache = if (serverId.isNullOrBlank()) ChatDeskBridgeCacheOps.mark(cache, target, localId, "FAILED", failure = "图片上传或发送失败")
                else ChatDeskBridgeCacheOps.mark(cache, target, localId, "SENT", serverId = serverId)
                save()
            }
        }
        return true
    }

    var mediaTasks by mutableStateOf<Map<String, BridgeMediaTask>>(emptyMap())
        private set
    var mediaAvailability by mutableStateOf<Map<String, Boolean>>(emptyMap())
        private set

    /** Checks the native raw-message cache for the current chat so summary-only media is labelled honestly. */
    fun refreshMediaAvailability(chatJid: String, messageIds: List<String>) {
        if (!initialized) return
        val key = ChatDeskBridgeCacheOps.canonical(cache, chatJid)
        val ids = messageIds.filter { it.isNotBlank() && !it.startsWith("local-") }.distinct()
        val owner = cache.ownJid
        if (ids.isEmpty()) return
        scope.launch {
            val result = ids.associateWith { chatPort.mediaAvailable(key, it) }
            main.post {
                if (cache.ownJid != owner || ChatDeskBridgeCacheOps.canonical(cache, chatJid) != key) return@post
                val next = mediaAvailability.toMutableMap()
                for ((id, available) in result) next[ChatDeskMediaPolicy.key(key, id)] = available
                mediaAvailability = next
            }
        }
    }

    private fun startMediaDownload(chatJid: String, line: ChatDeskLine) {
        val type = line.msgType.uppercase()
        if (type !in ChatDeskMediaPolicy.TYPES) { toast("不支持此类媒体下载"); return }
        if (line.mediaPath.isNotBlank() && File(line.mediaPath).isFile) return
        if (line.id.startsWith("local-")) { toast("本地文件无需下载"); return }
        val key = ChatDeskBridgeCacheOps.canonical(cache, chatJid)
        val taskKey = ChatDeskMediaPolicy.key(key, line.id)
        val owner = cache.ownJid
        if (mediaTasks[taskKey]?.state == "DOWNLOADING") return
        if (state.phase != "connected" || !initialized) {
            mediaTasks = mediaTasks + (taskKey to BridgeMediaTask("FAILED", "尚未连接 WhatsApp，请稍后重试"))
            toast("尚未连接 WhatsApp，无法下载")
            return
        }
        mediaTasks = mediaTasks + (taskKey to BridgeMediaTask("DOWNLOADING"))
        val dir = File(app.filesDir, "chatdesk_media").apply { mkdirs() }
        val stamp = System.currentTimeMillis()
        val out = when (type) {
            "IMAGE" -> File(dir, "img_${line.id.hashCode()}_$stamp.jpg")
            "AUDIO" -> File(dir, "voice_${line.id.hashCode()}_$stamp.ogg")
            "VIDEO" -> File(dir, "video_${line.id.hashCode()}_$stamp.mp4")
            "STICKER" -> File(dir, "sticker_${line.id.hashCode()}_$stamp.webp")
            else -> {
                val safeName = line.fileName.ifBlank { "file" }.replace(Regex("[^A-Za-z0-9._\\-\\u4e00-\\u9fff]"), "_").take(60).ifBlank { "file" }
                File(dir, "doc_${line.id.hashCode()}_${stamp}_$safeName")
            }
        }
        scope.launch {
            if (cache.ownJid != owner) return@launch
            val ok = runCatching { chatPort.download(key, line.id, type, out.absolutePath) }.getOrDefault(false)
            main.post {
                if (cache.ownJid != owner) { out.delete(); return@post }
                if (ok) {
                    val next = ChatDeskBridgeCacheOps.applyMediaDownloaded(cache, key, line.id, out.absolutePath)
                    if (next != cache) { cache = next; save() }
                    mediaTasks = mediaTasks - taskKey
                    mediaAvailability = mediaAvailability + (taskKey to true)
                } else {
                    runCatching { out.delete() }
                    if (mediaTasks[taskKey]?.state == "DOWNLOADING") {
                        val message = ChatDeskMediaPolicy.defaultFailure(type)
                        mediaTasks = mediaTasks + (taskKey to BridgeMediaTask("FAILED", message))
                        toast(message)
                    }
                }
            }
        }
        scope.launch {
            delay(30_000L)
            main.post {
                if (mediaTasks[taskKey]?.state == "DOWNLOADING") {
                    mediaTasks = mediaTasks + (taskKey to BridgeMediaTask("FAILED", "下载超时，请重试"))
                    toast("下载超时，请重试")
                }
            }
        }
    }

    fun downloadImage(chatJid: String, line: ChatDeskLine) {
        if (line.msgType.uppercase() != "IMAGE") { toast("这条消息不是图片"); return }
        startMediaDownload(chatJid, line)
    }

    fun sendDocument(chatJid: String, filePath: String, fileName: String, mimeType: String, caption: String): Boolean {
        if (state.phase != "connected" || !initialized) { toast("尚未连接 WhatsApp，文件未发送"); return false }
        val file = File(filePath)
        if (!file.isFile || file.length() <= 0L) { toast("无法读取要发送的文件"); return false }
        val now = System.currentTimeMillis()
        val owner = cache.ownJid
        val target = ChatDeskBridgeCacheOps.canonical(cache, chatJid)
        val localId = "local-doc-${java.util.UUID.randomUUID()}"
        val mime = mimeType.ifBlank { "application/octet-stream" }
        val name = fileName.ifBlank { file.name }
        cache = ChatDeskBridgeCacheOps.appendPendingDocument(cache, target, localId, filePath, name, mime, file.length(), caption, now)
        save()
        scope.launch {
            if (cache.ownJid != owner) return@launch
            val serverId = runCatching { chatPort.send(target, OutboundContent.Document(filePath, name, mime, caption.trim())) }.getOrNull()
            main.post {
                if (cache.ownJid != owner) return@post
                cache = if (serverId.isNullOrBlank()) ChatDeskBridgeCacheOps.mark(cache, target, localId, "FAILED", failure = "文件上传或发送失败")
                else ChatDeskBridgeCacheOps.mark(cache, target, localId, "SENT", serverId = serverId)
                save()
            }
        }
        return true
    }

    fun downloadAudio(chatJid: String, line: ChatDeskLine) {
        if (line.msgType.uppercase() != "AUDIO") { toast("这条消息不是语音"); return }
        startMediaDownload(chatJid, line)
    }

    fun downloadDocument(chatJid: String, line: ChatDeskLine) {
        if (line.msgType.uppercase() != "DOCUMENT") { toast("这条消息不是文件"); return }
        startMediaDownload(chatJid, line)
    }

    fun downloadVideo(chatJid: String, line: ChatDeskLine) {
        if (line.msgType.uppercase() != "VIDEO") { toast("这条消息不是视频"); return }
        startMediaDownload(chatJid, line)
    }

    fun downloadSticker(chatJid: String, line: ChatDeskLine) {
        if (line.msgType.uppercase() != "STICKER") { toast("这条消息不是贴纸"); return }
        startMediaDownload(chatJid, line)
    }

    /** Direct bubble action: dispatches by the media type already recorded on the line. */
    fun downloadMedia(chatJid: String, line: ChatDeskLine) {
        startMediaDownload(chatJid, line)
    }

    fun sendAudio(chatJid: String, filePath: String, durationSeconds: Int): Boolean {
        if (state.phase != "connected" || !initialized) { toast("尚未连接 WhatsApp，语音未发送"); return false }
        val file = File(filePath)
        if (!file.isFile || file.length() <= 0L) { toast("录音文件为空，语音未发送"); return false }
        val now = System.currentTimeMillis()
        val owner = cache.ownJid
        val target = ChatDeskBridgeCacheOps.canonical(cache, chatJid)
        val localId = "local-audio-${java.util.UUID.randomUUID()}"
        val duration = durationSeconds.coerceAtLeast(1)
        cache = ChatDeskBridgeCacheOps.appendPendingAudio(cache, target, localId, filePath, duration, now)
        save()
        scope.launch {
            if (cache.ownJid != owner) return@launch
            val serverId = runCatching { chatPort.send(target, OutboundContent.Audio(filePath, "audio/mp4", duration)) }.getOrNull()
            main.post {
                if (cache.ownJid != owner) return@post
                cache = if (serverId.isNullOrBlank()) ChatDeskBridgeCacheOps.mark(cache, target, localId, "FAILED", failure = "语音上传或发送失败")
                else ChatDeskBridgeCacheOps.mark(cache, target, localId, "SENT", serverId = serverId)
                save()
            }
        }
        return true
    }

    fun sendVideo(chatJid: String, filePath: String, caption: String, mimeType: String, durationSeconds: Int): Boolean {
        if (state.phase != "connected" || !initialized) { toast("尚未连接 WhatsApp，视频未发送"); return false }
        val file = File(filePath)
        if (!file.isFile || file.length() <= 0L) { toast("无法读取要发送的视频"); return false }
        val now = System.currentTimeMillis()
        val owner = cache.ownJid
        val target = ChatDeskBridgeCacheOps.canonical(cache, chatJid)
        val localId = "local-video-${java.util.UUID.randomUUID()}"
        val mime = mimeType.ifBlank { "video/mp4" }
        val duration = durationSeconds.coerceAtLeast(1)
        cache = ChatDeskBridgeCacheOps.appendPendingVideo(cache, target, localId, filePath, duration, mime, caption, now)
        save()
        scope.launch {
            if (cache.ownJid != owner) return@launch
            val serverId = runCatching { chatPort.send(target, OutboundContent.Video(filePath, caption.trim(), mime, duration)) }.getOrNull()
            main.post {
                if (cache.ownJid != owner) return@post
                cache = if (serverId.isNullOrBlank()) ChatDeskBridgeCacheOps.mark(cache, target, localId, "FAILED", failure = "视频上传或发送失败")
                else ChatDeskBridgeCacheOps.mark(cache, target, localId, "SENT", serverId = serverId)
                save()
            }
        }
        return true
    }

    fun retryMessage(chatJid: String, line: ChatDeskLine) {
        if (state.phase != "connected" || !initialized) { toast("尚未连接 WhatsApp，无法重发"); return }
        if (!line.fromMe || line.deleted || line.status.uppercase() != "FAILED") { toast("只有发送失败的消息可以重发"); return }
        val type = line.msgType.uppercase()
        if (type !in setOf("TEXT", "IMAGE", "DOCUMENT", "VIDEO", "AUDIO", "LOCATION", "CONTACT", "POLL")) { toast("暂不支持重发此类消息"); return }
        val owner = cache.ownJid
        val key = ChatDeskBridgeCacheOps.canonical(cache, chatJid)
        if (type != "TEXT" && type != "LOCATION" && type != "CONTACT" && type != "POLL" && (line.mediaPath.isBlank() || !File(line.mediaPath).isFile)) { toast("原始媒体文件已不存在，无法重发"); return }
        val next = ChatDeskBridgeCacheOps.markRetrying(cache, key, line.id)
        if (next == cache) return
        cache = next
        save()
        val caption = when (type) {
            "IMAGE" -> line.text.takeUnless { it == "[图片]" }.orEmpty()
            "DOCUMENT" -> line.text.takeUnless { it.startsWith("[文件]") }.orEmpty()
            "VIDEO" -> line.text.takeUnless { it.startsWith("[视频]") }.orEmpty()
            else -> ""
        }
        scope.launch {
            if (cache.ownJid != owner) return@launch
            val serverId = runCatching { when (type) {
                "TEXT" -> chatPort.sendText(key, line.text)
                "IMAGE" -> chatPort.send(key, OutboundContent.Image(line.mediaPath, caption, line.mimeType.ifBlank { "image/jpeg" }))
                "DOCUMENT" -> chatPort.send(key, OutboundContent.Document(line.mediaPath, line.fileName.ifBlank { File(line.mediaPath).name }, line.mimeType.ifBlank { "application/octet-stream" }, caption))
                "VIDEO" -> chatPort.send(key, OutboundContent.Video(line.mediaPath, caption, line.mimeType.ifBlank { "video/mp4" }, line.durationSeconds.coerceAtLeast(1)))
                "AUDIO" -> chatPort.send(key, OutboundContent.Audio(line.mediaPath, line.mimeType.ifBlank { "audio/mp4" }, line.durationSeconds.coerceAtLeast(1)))
                "LOCATION" -> chatPort.send(key, OutboundContent.Location(line.latitude, line.longitude, line.locationName.ifBlank { "我的位置" }))
                "CONTACT" -> chatPort.send(key, OutboundContent.Contact(line.contactName, line.contactPhone))
                "POLL" -> chatPort.send(key, OutboundContent.Poll(line.pollQuestion, line.pollOptions.joinToString("\n"), line.pollSelectable))
                else -> null
            } }.getOrNull()
            main.post {
                if (cache.ownJid != owner) return@post
                cache = if (serverId.isNullOrBlank()) ChatDeskBridgeCacheOps.mark(cache, key, line.id, "FAILED", failure = "重发失败")
                else ChatDeskBridgeCacheOps.mark(cache, key, line.id, "SENT", serverId = serverId)
                save()
                if (serverId.isNullOrBlank()) toast("重发失败")
            }
        }
    }

    fun sendLocation(chatJid: String, latitude: Double, longitude: Double, name: String = "我的位置"): Boolean {
        if (state.phase != "connected" || !initialized) { toast("尚未连接 WhatsApp，位置未发送"); return false }
        if (latitude !in -90.0..90.0 || longitude !in -180.0..180.0) { toast("定位坐标无效，位置未发送"); return false }
        val now = System.currentTimeMillis()
        val owner = cache.ownJid
        val target = ChatDeskBridgeCacheOps.canonical(cache, chatJid)
        val localId = "local-location-${java.util.UUID.randomUUID()}"
        cache = ChatDeskBridgeCacheOps.appendPendingLocation(cache, target, localId, latitude, longitude, name, now)
        save()
        scope.launch {
            if (cache.ownJid != owner) return@launch
            val serverId = runCatching { chatPort.send(target, OutboundContent.Location(latitude, longitude, name)) }.getOrNull()
            main.post {
                if (cache.ownJid != owner) return@post
                cache = if (serverId.isNullOrBlank()) ChatDeskBridgeCacheOps.mark(cache, target, localId, "FAILED", failure = "位置发送失败")
                else ChatDeskBridgeCacheOps.mark(cache, target, localId, "SENT", serverId = serverId)
                save()
                if (serverId.isNullOrBlank()) toast("位置发送失败")
            }
        }
        return true
    }

    fun sendContact(chatJid: String, name: String, phone: String): Boolean {
        if (state.phase != "connected" || !initialized) { toast("尚未连接 WhatsApp，联系人名片未发送"); return false }
        val cleanName = name.trim()
        if (cleanName.isEmpty()) { toast("联系人名称为空，未发送"); return false }
        val cleanPhone = phone.trim()
        val now = System.currentTimeMillis()
        val owner = cache.ownJid
        val target = ChatDeskBridgeCacheOps.canonical(cache, chatJid)
        val localId = "local-contact-${java.util.UUID.randomUUID()}"
        cache = ChatDeskBridgeCacheOps.appendPendingContact(cache, target, localId, cleanName, cleanPhone, now)
        save()
        scope.launch {
            if (cache.ownJid != owner) return@launch
            val serverId = runCatching { chatPort.send(target, OutboundContent.Contact(cleanName, cleanPhone)) }.getOrNull()
            main.post {
                if (cache.ownJid != owner) return@post
                cache = if (serverId.isNullOrBlank()) ChatDeskBridgeCacheOps.mark(cache, target, localId, "FAILED", failure = "联系人名片发送失败")
                else ChatDeskBridgeCacheOps.mark(cache, target, localId, "SENT", serverId = serverId)
                save()
                if (serverId.isNullOrBlank()) toast("联系人名片发送失败")
            }
        }
        return true
    }

    fun sendPoll(chatJid: String, question: String, options: List<String>, selectableCount: Int): Boolean {
        if (state.phase != "connected" || !initialized) { toast("尚未连接 WhatsApp，投票未发送"); return false }
        val cleanQuestion = question.trim()
        val cleanOptions = options.map { it.trim() }.filter { it.isNotEmpty() }
        if (cleanQuestion.isEmpty() || cleanOptions.size < 2) { toast("投票需要一个问题与至少两个选项"); return false }
        val selectable = selectableCount.coerceIn(1, cleanOptions.size)
        val now = System.currentTimeMillis()
        val owner = cache.ownJid
        val target = ChatDeskBridgeCacheOps.canonical(cache, chatJid)
        val localId = "local-poll-${java.util.UUID.randomUUID()}"
        val next = ChatDeskBridgeCacheOps.appendPendingPoll(cache, target, localId, cleanQuestion, cleanOptions, selectable, now)
        if (next == cache) return false
        cache = next
        save()
        scope.launch {
            if (cache.ownJid != owner) return@launch
            val serverId = runCatching { chatPort.send(target, OutboundContent.Poll(cleanQuestion, cleanOptions.joinToString("\n"), selectable)) }.getOrNull()
            main.post {
                if (cache.ownJid != owner) return@post
                cache = if (serverId.isNullOrBlank()) ChatDeskBridgeCacheOps.mark(cache, target, localId, "FAILED", failure = "投票发送失败")
                else ChatDeskBridgeCacheOps.mark(cache, target, localId, "SENT", serverId = serverId)
                save()
                if (serverId.isNullOrBlank()) toast("投票发送失败")
            }
        }
        return true
    }

    fun markPlayed(chatJid: String, line: ChatDeskLine) {
        if (state.phase != "connected" || !initialized) return
        val key = ChatDeskBridgeCacheOps.canonical(cache, chatJid)
        val target = ChatDeskBridgeCacheOps.playedReceiptTarget(cache, key, line.id) ?: return
        scope.launch {
            val ok = ChatDeskNativeBridge.markPlayed(key, target.first, target.second)
            main.post {
                if (ok) {
                    val next = ChatDeskBridgeCacheOps.markPlayedSent(cache, key, target.first)
                    if (next != cache) { cache = next; save() }
                } else {
                    toast("已播放回执发送失败")
                }
            }
        }
    }

    fun sendReaction(chatJid: String, line: ChatDeskLine, emoji: String) {
        if (state.phase != "connected" || !initialized) { toast("尚未连接 WhatsApp，无法发送表情"); return }
        if (line.id.startsWith("local-")) { toast("消息尚未发送完成，稍后再试"); return }
        scope.launch {
            val ok = ChatDeskNativeBridge.sendReaction(chatJid, line.id, line.fromMe, line.senderJid, emoji)
            main.post {
                if (ok) { cache = ChatDeskBridgeCacheOps.applyLocalReaction(cache, chatJid, line.id, emoji); save() }
                else toast("表情发送失败")
            }
        }
    }

    fun editMessage(chatJid: String, line: ChatDeskLine, raw: String) {
        val text = raw.trim()
        if (text.isEmpty()) return
        if (!line.fromMe) { toast("只能编辑自己发出的消息"); return }
        if (state.phase != "connected" || !initialized) { toast("尚未连接 WhatsApp，无法编辑消息"); return }
        if (line.id.startsWith("local-")) { toast("消息尚未发送完成，稍后再试"); return }
        scope.launch {
            val ok = ChatDeskNativeBridge.editMessage(chatJid, line.id, text)
            main.post {
                if (ok) { cache = ChatDeskBridgeCacheOps.applyLocalEdit(cache, chatJid, line.id, text); save() }
                else toast("编辑消息失败")
            }
        }
    }

    fun revokeMessage(chatJid: String, line: ChatDeskLine) {
        if (!line.fromMe) { toast("只能撤回自己发出的消息"); return }
        if (state.phase != "connected" || !initialized) { toast("尚未连接 WhatsApp，无法撤回消息"); return }
        if (line.id.startsWith("local-")) { toast("消息尚未发送完成，稍后再试"); return }
        scope.launch {
            val ok = ChatDeskNativeBridge.revokeMessage(chatJid, line.id)
            main.post {
                if (ok) { cache = ChatDeskBridgeCacheOps.applyLocalRevoke(cache, chatJid, line.id); save() }
                else toast("撤回消息失败")
            }
        }
    }

    fun threadName(jid: String): String =
        cache.threads.firstOrNull { it.jid == jid }?.name?.ifBlank { null }
            ?: cache.contactNames[ChatDeskBridgeCacheOps.canonical(cache, jid)]?.ifBlank { null }
            ?: cache.ownJid.takeIf { it == jid }?.let { "我自己" }
            ?: ChatDeskBridgeCacheOps.shortBridgeJid(jid)

    private fun toast(message: String) {
        main.post { Toast.makeText(app, message, Toast.LENGTH_LONG).show() }
    }

    companion object {
        private const val DEFAULT_EPHEMERAL_KEY = "__default__"
        private const val LINK_PREVIEWS_KEY = "__linkpreviews__"
        internal fun withPort(context: Context, port: ChatBridgePort): ChatDeskBridgeManager = ChatDeskBridgeManager(context, port)
        @Volatile private var instance: ChatDeskBridgeManager? = null
        fun get(context: Context): ChatDeskBridgeManager =
            instance ?: synchronized(this) { instance ?: ChatDeskBridgeManager(context).also { instance = it } }
    }
}
