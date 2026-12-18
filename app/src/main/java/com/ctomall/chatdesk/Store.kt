package com.ctomall.chatdesk

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID

enum class TabId(val label: String, val icon: String) {
    Chats("聊天", "chat"),
    Calls("通话", "call"),
    Updates("更新", "status"),
    Tools("工具", "tools")
}

sealed interface Screen {
    data class Tab(val tab: TabId) : Screen
    data class ChatDetail(val id: String) : Screen
    data class Contact(val id: String) : Screen
    data class SettingsDetail(val key: String) : Screen
    data class Feature(val key: String) : Screen
    data object Settings : Screen
    data object Update : Screen
    data object About : Screen
}

enum class MenuKind { ChatList, Calls, Tools, Chat, Contact }
data class MenuState(val kind: MenuKind, val chatId: String? = null)

enum class SheetKind {
    NewChat, CallPicker, Attach, QuickReplies, PhotoPicker, Emoji, Dialer, Schedule, Favorites,
    CallSearch, SettingsSearch, ChatSearch, StatusComposer, Profile, Qr, Link
}
data class SheetState(val kind: SheetKind, val chatId: String? = null)

enum class DialogKind { Risk, Block, Report, ClearCalls, MetricInfo, ClearData }
data class DialogState(val kind: DialogKind, val chatId: String? = null)

data class ToastInfo(val id: Long, val text: String)
data class ThemeSweep(val id: Long, val x: Float, val y: Float)

data class CallTarget(
    val id: String = "",
    val name: String,
    val phone: String = "",
    val avatar: String = "blue",
    val icon: String? = "person",
    val initials: String? = null
)

data class CallState(
    val target: CallTarget,
    val connected: Boolean = false,
    val elapsed: Int = 0,
    val muted: Boolean = false,
    val speaker: Boolean = false
)

fun Chat.toCallTarget(): CallTarget = CallTarget(
    id = id, name = name, phone = phone ?: "", avatar = avatar, icon = icon, initials = initials
)

fun formatDuration(seconds: Int): String {
    val s = seconds.coerceAtLeast(0)
    return "%02d:%02d".format(Locale.ROOT, s / 60, s % 60)
}

class ChatDeskStore(private val context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences("chatdesk_state", Context.MODE_PRIVATE)
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val ids = mutableSetOf<String>()

    var data by mutableStateOf(loadState())
        private set

    var stack by mutableStateOf<List<Screen>>(listOf(Screen.Tab(TabId.Chats)))
        private set
    var menu by mutableStateOf<MenuState?>(null)
    var sheet by mutableStateOf<SheetState?>(null)
    var dialog by mutableStateOf<DialogState?>(null)
    var storyIndex by mutableStateOf<Int?>(null)
    var call by mutableStateOf<CallState?>(null)
    var toast by mutableStateOf<ToastInfo?>(null)
    var chatSearch by mutableStateOf("")
    var themeSweep by mutableStateOf<ThemeSweep?>(null)
    val drafts = mutableStateMapOf<String, String>()

    val screen: Screen
        get() = stack.last()

    private fun loadState(): AppData {
        val raw = prefs.getString(KEY_STATE, null)
        if (!raw.isNullOrBlank()) {
            try {
                return json.decodeFromString(AppData.serializer(), raw)
            } catch (_: Exception) {
                // 损坏或旧格式时回到干净的示例数据。
            }
        }
        return seedData()
    }

    private fun persist() {
        val snapshot = data
        scope.launch {
            withContext(Dispatchers.IO) {
                prefs.edit().putString(KEY_STATE, json.encodeToString(snapshot)).apply()
            }
        }
    }

    private fun freshId(prefix: String): String {
        val id = prefix + "-" + UUID.randomUUID().toString().take(10)
        ids.add(id)
        return id
    }

    fun update(transform: (AppData) -> AppData) {
        data = transform(data)
        persist()
    }

    fun showToast(text: String) {
        toast = ToastInfo(System.nanoTime(), text)
    }

    fun dismissToast(id: Long) {
        if (toast?.id == id) toast = null
    }

    // Navigation
    fun switchTab(tab: TabId) {
        dismissTransientOverlays()
        chatSearch = ""
        stack = listOf(Screen.Tab(tab))
    }

    fun navigate(destination: Screen) {
        dismissTransientOverlays()
        stack = stack + destination
    }

    fun goBack() {
        if (stack.size > 1) stack = stack.dropLast(1)
    }

    fun handleBack(): Boolean {
        if (call != null) {
            endCall()
            return true
        }
        if (storyIndex != null) {
            closeStory()
            return true
        }
        if (menu != null || sheet != null || dialog != null) {
            dismissTransientOverlays()
            return true
        }
        if (stack.size > 1) {
            stack = stack.dropLast(1)
            return true
        }
        val root = screen as? Screen.Tab
        if (root != null && root.tab != TabId.Chats) {
            stack = listOf(Screen.Tab(TabId.Chats))
            return true
        }
        return false
    }

    fun dismissTransientOverlays() {
        menu = null
        sheet = null
        dialog = null
    }

    fun openMenu(kind: MenuKind, chatId: String? = null) {
        dismissTransientOverlays()
        menu = MenuState(kind, chatId)
    }

    fun openSheet(kind: SheetKind, chatId: String? = null) {
        dismissTransientOverlays()
        sheet = SheetState(kind, chatId)
    }

    fun openDialog(kind: DialogKind, chatId: String? = null) {
        dismissTransientOverlays()
        dialog = DialogState(kind, chatId)
    }

    fun chat(id: String): Chat? = data.chats.firstOrNull { it.id == id }
    fun messages(chatId: String): List<Message> = data.messages[chatId].orEmpty()
    fun unreadTotal(): Int = data.chats.sumOf { it.unread }

    fun draft(chatId: String): String = drafts[chatId].orEmpty()

    fun setDraft(chatId: String, text: String) {
        drafts[chatId] = text
    }

    fun appendDraft(chatId: String, text: String) {
        drafts[chatId] = drafts[chatId].orEmpty() + text
    }

    fun openChat(id: String) {
        val c = chat(id) ?: return
        dismissTransientOverlays()
        if (c.unread > 0) {
            update { d -> d.copy(chats = d.chats.map { if (it.id == id) it.copy(unread = 0) else it }) }
        }
        chatSearch = ""
        stack = stack + Screen.ChatDetail(id)
    }

    fun openContact(id: String) {
        if (chat(id) == null) {
            showToast("只有示例联系人可查看资料")
            return
        }
        navigate(Screen.Contact(id))
    }

    @Suppress("unused")
    fun openSettings() = navigate(Screen.Settings)

    fun markAllRead() {
        update { d -> d.copy(chats = d.chats.map { it.copy(unread = 0) }) }
        showToast("已全部标为已读")
    }

    fun toggleContact(id: String) {
        val c = chat(id) ?: return
        update { d -> d.copy(chats = d.chats.map { if (it.id == id) it.copy(inContacts = !c.inContacts) else it }) }
        showToast(if (!c.inContacts) "已添加到联系人（演示）" else "已从联系人中移除（演示）")
    }

    fun toggleMute(id: String) {
        val c = chat(id) ?: return
        update { d -> d.copy(chats = d.chats.map { if (it.id == id) it.copy(muted = !c.muted) else it }) }
        showToast(if (!c.muted) "已静音通知" else "已取消静音")
    }

    fun toggleLock(id: String) {
        val c = chat(id) ?: return
        update { d -> d.copy(chats = d.chats.map { if (it.id == id) it.copy(locked = !c.locked) else it }) }
        showToast(if (!c.locked) "聊天已锁定（演示）" else "已取消聊天锁定")
    }

    fun blockChat(id: String) {
        val c = chat(id) ?: return
        update { d -> d.copy(chats = d.chats.map { if (it.id == id) it.copy(blocked = true) else it }) }
        showToast("已拉黑（演示）")
    }

    fun unblockChat(id: String) {
        update { d -> d.copy(chats = d.chats.map { if (it.id == id) it.copy(blocked = false) else it }) }
        showToast("已解除拉黑")
    }

    fun reportChat(id: String) {
        update { d -> d.copy(chats = d.chats.map { if (it.id == id) it.copy(reported = true) else it }) }
        showToast("已提交举报（演示）")
    }

    private fun nowTime(): String = SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date())

    private fun addMessage(chatId: String, message: Message) {
        val c = chat(chatId) ?: return
        update { d ->
            val previous = d.messages[chatId].orEmpty()
            val preview = when (message.type) {
                "image" -> "图片"
                "location" -> "位置：" + (message.title ?: "共享位置")
                else -> message.text
            }
            val updatedChat = c.copy(preview = preview, time = nowTime(), unread = 0)
            d.copy(
                messages = d.messages + (chatId to (previous + message)),
                chats = d.chats.map { if (it.id == chatId) updatedChat else it }
            )
        }
    }

    private fun scheduleOutgoingStatus(chatId: String, messageId: String) {
        scope.launch {
            delay(480)
            setMessageStatus(chatId, messageId, "delivered")
            delay(1170)
            setMessageStatus(chatId, messageId, "read")
        }
    }

    private fun setMessageStatus(chatId: String, messageId: String, status: String) {
        update { d ->
            val list = d.messages[chatId] ?: return@update d
            val changed = list.map { if (it.id == messageId) it.copy(status = status) else it }
            d.copy(messages = d.messages + (chatId to changed))
        }
    }

    fun sendText(chatId: String, text: String) {
        val trimmed = text.trim()
        if (trimmed.isEmpty() || chat(chatId)?.blocked == true) return
        val message = Message(id = freshId("m"), from = "me", text = trimmed, time = nowTime(), status = "sent")
        addMessage(chatId, message)
        scheduleOutgoingStatus(chatId, message.id)
        drafts[chatId] = ""
    }

    fun sendImage(chatId: String, variant: String) {
        if (chat(chatId)?.blocked == true) return
        val message = Message(
            id = freshId("m"), from = "me", type = "image", text = "示例图片",
            variant = variant, time = nowTime(), status = "sent"
        )
        addMessage(chatId, message)
        scheduleOutgoingStatus(chatId, message.id)
    }

    fun sendLocation(chatId: String) {
        if (chat(chatId)?.blocked == true) return
        val message = Message(
            id = freshId("m"), from = "me", type = "location",
            title = "Ctomall 体验中心", subtitle = "上海市徐汇区 · 原型位置示例",
            time = nowTime(), status = "sent"
        )
        addMessage(chatId, message)
        scheduleOutgoingStatus(chatId, message.id)
        showToast("已发送示例位置")
    }

    fun clearChat(chatId: String) {
        if (chat(chatId) == null) return
        update { d ->
            d.copy(
                messages = d.messages + (chatId to emptyList()),
                chats = d.chats.map { if (it.id == chatId) it.copy(preview = "", time = "") else it }
            )
        }
        showToast("聊天记录已清空")
    }

    fun dayLabel(chatId: String): String {
        val last = messages(chatId).lastOrNull()?.time.orEmpty()
        if (Regex("^\\d{1,2}:\\d{2}$").matches(last)) return "今天"
        if (last.startsWith("昨天")) return "昨天"
        val m = Regex("^(\\d{1,2})/(\\d{1,2})").find(last)
        if (m != null) return "${m.groupValues[1].toInt()}月${m.groupValues[2].toInt()}日"
        return "最近"
    }

    // Calls
    fun startCall(target: CallTarget) {
        dismissTransientOverlays()
        storyIndex = null
        call = CallState(target = target)
    }

    fun updateCall(block: (CallState) -> CallState) {
        call = call?.let(block)
    }

    fun toggleCallMute() {
        call = call?.let { it.copy(muted = !it.muted) }
    }

    fun toggleCallSpeaker() {
        call = call?.let { it.copy(speaker = !it.speaker) }
    }

    fun endCall() {
        val c = call ?: return
        call = null
        val log = CallLog(
            id = freshId("call"), chatId = c.target.id, title = c.target.name,
            phone = c.target.phone, dir = "outgoing", time = "刚刚"
        )
        update { it.copy(calls = listOf(log) + it.calls) }
        showToast(if (c.connected) "通话已结束 · ${formatDuration(c.elapsed)}" else "已取消呼叫")
    }

    fun clearCalls() {
        update { it.copy(calls = emptyList()) }
        showToast("通话记录已清除")
    }

    fun restoreCalls() {
        update { it.copy(calls = seedData().calls) }
        showToast("已恢复示例通话记录")
    }

    // Statuses
    fun openStory(index: Int) {
        val items = data.statuses
        if (index !in items.indices) return
        dismissTransientOverlays()
        if (!items[index].seen) {
            update { d ->
                d.copy(statuses = d.statuses.mapIndexed { i, s -> if (i == index) s.copy(seen = true) else s })
            }
        }
        storyIndex = index
    }

    fun closeStory() {
        storyIndex = null
    }

    fun nextStory() {
        val index = storyIndex ?: return
        val next = index + 1
        if (next >= data.statuses.size) {
            storyIndex = null
        } else {
            openStory(next)
        }
    }

    fun prevStory() {
        val index = storyIndex ?: return
        openStory((index - 1).coerceAtLeast(0))
    }

    fun publishStatus(text: String, bg: String) {
        val trimmed = text.trim()
        if (trimmed.isEmpty()) {
            showToast("先写点近况文字")
            return
        }
        val s = StatusItem(
            id = freshId("status"), name = "我的近况", avatar = "ink", initials = "C",
            time = "刚刚", bg = bg, glyph = trimmed.take(2), caption = trimmed
        )
        update { it.copy(statuses = listOf(s) + it.statuses) }
        storyIndex = 0
        showToast("近况已发布到本机")
    }

    // Settings and lifecycle
    fun updateSettings(block: (SettingsData) -> SettingsData) {
        update { it.copy(settings = block(it.settings)) }
    }

    fun setTheme(value: String, originX: Float? = null, originY: Float? = null) {
        updateSettings { it.copy(theme = value) }
        themeSweep = ThemeSweep(System.nanoTime(), originX ?: -1f, originY ?: -1f)
        showToast(when (value) {
            "light" -> "已切换为浅色主题"
            "dark" -> "已切换为深色主题"
            else -> "主题将跟随系统"
        })
    }

    fun clearThemeSweep(id: Long) {
        if (themeSweep?.id == id) themeSweep = null
    }

    fun resetDemoData() {
        data = seedData()
        persist()
        stack = listOf(Screen.Tab(TabId.Chats))
        dismissTransientOverlays()
        storyIndex = null
        call = null
        chatSearch = ""
        showToast("演示数据已重置")
    }

    companion object {
        private const val KEY_STATE = "state_v1"
    }
}
