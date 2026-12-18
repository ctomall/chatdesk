package com.ctomall.chatdesk

import android.content.Context
import android.content.Intent
import android.net.Uri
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
import org.json.JSONObject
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
    data object Link : Screen
    data object WuppChats : Screen
    data class WuppChatDetail(val jid: String) : Screen
    data object WuppContacts : Screen
    data class WuppContactDetail(val jid: String) : Screen
    data object WuppGroups : Screen
    data class WuppGroupDetail(val jid: String) : Screen
    data object WuppStatuses : Screen
    data class WuppStatusView(val id: String) : Screen
    data object WuppPrivacy : Screen
    data object WuppStatusCompose : Screen
    data object WuppGlobalSearch : Screen
    data object WuppBackup : Screen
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

private data class SavedEntry(val key:String, val kind:String, val body:String, val time:Long)
private data class SavedPerson(val key:String, val name:String, val phone:String, val favorite:Boolean)

class ChatDeskStore(private val context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences("chatdesk_state", Context.MODE_PRIVATE)
    private val workspace = context.applicationContext.getSharedPreferences("workspace_v2", Context.MODE_PRIVATE)
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val ids = mutableSetOf<String>()

    var data by mutableStateOf(loadState())
        private set

    init {
        if (prefs.getString(KEY_STATE, null).isNullOrBlank()) persist()
    }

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
            } catch (_: Exception) { /* fall through to migration */ }
        }
        return migrateLegacyInto(migrateWorkspaceV2()) ?: emptyData()
    }

    /** Keep only user-written text from the 2.0.3 demo store; stock seed content is discarded. */
    private fun migrateLegacyInto(base: AppData?): AppData? {
        val raw = prefs.getString("state_v1", null) ?: return base
        val root = runCatching { JSONObject(raw) }.getOrNull() ?: return base
        val userMessageId = Regex("^m-[0-9a-f]{8}-[0-9a-f].*")
        val userStatusId = Regex("^status-[0-9a-f]{8}-[0-9a-f].*")
        val notes = mutableListOf<Message>()
        root.optJSONObject("messages")?.let { map ->
            for (key in map.keys()) {
                val rows = map.optJSONArray(key) ?: continue
                for (i in 0 until rows.length()) {
                    val m = rows.optJSONObject(i) ?: continue
                    if (m.optString("id").matches(userMessageId) && m.optString("from") == "me" && m.optString("type","text") == "text") {
                        val text = m.optString("text")
                        if (text.isNotBlank()) notes += Message(id = m.getString("id"), from = "me", text = text, time = m.optString("time","旧版"))
                    }
                }
            }
        }
        val legacyStatuses = mutableListOf<StatusItem>()
        root.optJSONArray("statuses")?.let { rows ->
            for (i in 0 until rows.length()) {
                val s = rows.optJSONObject(i) ?: continue
                if (!s.optString("id").matches(userStatusId)) continue
                val caption = s.optString("caption")
                if (caption.isBlank()) continue
                legacyStatuses += StatusItem(
                    id = s.getString("id"), name = "我的旧版近况", avatar = "ink", initials = "C",
                    time = "旧版", bg = s.optString("bg","mint"), glyph = caption.take(2), caption = caption
                )
            }
        }
        val stockReplies = setOf("好的，收到！","感谢您的咨询，我们马上为您处理。","方便留下您的订单号吗？","您的订单已发出，请留意物流信息。")
        val oldSettings = root.optJSONObject("settings")
        val customReplies = mutableListOf<String>()
        oldSettings?.optJSONArray("quickReplies")?.let { rows ->
            for (i in 0 until rows.length()) {
                val text = rows.optString(i).trim()
                if (text.isNotBlank() && text !in stockReplies) customReplies += text
            }
        }
        val oldGreeting = oldSettings?.optString("greetingText").orEmpty().takeUnless { it.isBlank() || it == "您好！感谢联系 Ctomall，请问有什么可以帮您？" }.orEmpty()
        val oldAway = oldSettings?.optString("awayText").orEmpty().takeUnless { it.isBlank() || it == "我们现在不在线，会在下一个工作日尽快回复您。" }.orEmpty()
        if (notes.isEmpty() && legacyStatuses.isEmpty() && customReplies.isEmpty() && oldGreeting.isBlank() && oldAway.isBlank()) return base
        val b = base ?: emptyData()
        val notesChat = Chat(
            id = "local-legacy-notes", kind = "self", name = "旧版本机记录", icon = "doc",
            avatar = "ink", initials = "C", inContacts = true, preview = notes.lastOrNull()?.text.orEmpty()
        )
        return b.copy(
            chats = if (notes.isEmpty()) b.chats else b.chats + notesChat,
            messages = if (notes.isEmpty()) b.messages else b.messages + (notesChat.id to notes),
            statuses = b.statuses + legacyStatuses,
            settings = b.settings.copy(
                quickReplies = (b.settings.quickReplies + customReplies).distinct(),
                greetingText = b.settings.greetingText.ifBlank { oldGreeting },
                greetingEnabled = b.settings.greetingEnabled || (b.settings.greetingText.isBlank() && oldGreeting.isNotBlank()),
                awayText = b.settings.awayText.ifBlank { oldAway },
                awayEnabled = b.settings.awayEnabled || (b.settings.awayText.isBlank() && oldAway.isNotBlank())
            )
        )
    }

    /** Import only user-created local records from v2.2.0; never re-create the old sample chats. */
    private fun migrateWorkspaceV2(): AppData? {
        val values = workspace.all
        val entries = values.mapNotNull { (key, value) ->
            if (!key.startsWith("entry:") || value !is String) null else runCatching {
                val o = JSONObject(value)
                SavedEntry(key, o.getString("kind"), o.getString("body"), o.getLong("time"))
            }.getOrNull()
        }.sortedBy { it.time }
        val people = values.mapNotNull { (key, value) ->
            if (!key.startsWith("person:") || value !is String) null else runCatching {
                val o = JSONObject(value)
                SavedPerson(key, o.getString("name"), o.optString("phone"), o.optBoolean("favorite"))
            }.getOrNull()
        }
        if (entries.isEmpty() && people.isEmpty()) return null
        val stamp = SimpleDateFormat("MM/dd HH:mm", Locale.getDefault())
        val avatars = listOf("coral", "sage", "sky", "pink", "violet", "gold")
        val chats = mutableListOf<Chat>()
        val messages = mutableMapOf<String, List<Message>>()
        people.forEachIndexed { index, p ->
            val thread = entries.filter { it.kind == "thread:${p.key}" }
            val chatId = "local-${p.key.removePrefix("person:").take(12)}"
            val last = thread.lastOrNull()
            chats += Chat(
                id = chatId, kind = "contact", name = p.name, phone = p.phone,
                avatar = avatars[index % avatars.size], initials = p.name.take(2).uppercase(),
                inContacts = true, favorite = p.favorite, preview = last?.body.orEmpty(),
                time = last?.let { stamp.format(Date(it.time)) }.orEmpty()
            )
            messages[chatId] = thread.map {
                Message(id = it.key, from = "me", text = it.body, time = stamp.format(Date(it.time)))
            }
        }
        val notes = entries.filter { it.kind !in setOf("story", "常用语", "问候消息", "离开消息", "dial") && !it.kind.startsWith("thread:") }
        if (notes.isNotEmpty()) {
            chats += Chat(
                id = "local-drafts", kind = "self", name = "本机草稿", icon = "pencil",
                avatar = "ink", initials = "C", inContacts = true,
                preview = notes.last().body, time = stamp.format(Date(notes.last().time))
            )
            messages["local-drafts"] = notes.map {
                Message(id = it.key, from = "me", text = it.body, time = stamp.format(Date(it.time)))
            }
        }
        val quick = entries.filter { it.kind == "常用语" }.map { it.body }.distinct()
        val stories = entries.filter { it.kind == "story" }.sortedByDescending { it.time }.map { e ->
            val obj = runCatching { JSONObject(e.body) }.getOrNull()
            val text = obj?.optString("text")?.takeIf { it.isNotBlank() } ?: e.body
            StatusItem(
                id = e.key, name = "我的近况", avatar = "ink", initials = "C",
                time = stamp.format(Date(e.time)), bg = obj?.optString("bg") ?: "mint",
                glyph = text.take(2), caption = text
            )
        }
        val calls = entries.filter { it.kind == "dial" }.sortedByDescending { it.time }.map {
            CallLog(id = it.key, title = "系统拨号", phone = it.body, dir = "dial", time = stamp.format(Date(it.time)))
        }
        val greeting = entries.lastOrNull { it.kind == "问候消息" }?.body.orEmpty()
        val away = entries.lastOrNull { it.kind == "离开消息" }?.body.orEmpty()
        return AppData(
            schemaVersion = 2, chats = chats, messages = messages, calls = calls, statuses = stories,
            settings = SettingsData(
                theme = workspace.getString("theme", null) ?: "light", quickReplies = quick,
                greetingEnabled = greeting.isNotBlank(), greetingText = greeting,
                awayEnabled = away.isNotBlank(), awayText = away
            )
        )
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

    /** Add a local contact and conversation. No address book or network access is used. */
    fun addLocalContact(name: String, phone: String): String? {
        val n = name.trim().ifBlank { phone.trim() }
        if (n.isBlank()) return null
        val id = freshId("local")
        val avatars = listOf("coral", "sage", "sky", "pink", "violet", "gold")
        val avatar = avatars[(data.chats.size) % avatars.size]
        val initials = n.take(2).uppercase()
        update { d ->
            d.copy(chats = d.chats + Chat(
                id = id, kind = "contact", name = n, phone = phone.trim().takeIf { it.isNotBlank() },
                avatar = avatar, initials = initials, inContacts = true, time = nowTime()
            ))
        }
        return id
    }

    fun toggleFavorite(id: String) {
        val c = chat(id) ?: return
        update { d -> d.copy(chats = d.chats.map { if (it.id == id) it.copy(favorite = !c.favorite) else it }) }
    }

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
            showToast("只有本机联系人可查看资料")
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
        showToast(if (!c.inContacts) "已在本机收藏联系人" else "已取消本机收藏")
    }

    fun toggleMute(id: String) {
        val c = chat(id) ?: return
        update { d -> d.copy(chats = d.chats.map { if (it.id == id) it.copy(muted = !c.muted) else it }) }
        showToast(if (!c.muted) "已静音通知" else "已取消静音")
    }

    fun toggleLock(id: String) {
        val c = chat(id) ?: return
        update { d -> d.copy(chats = d.chats.map { if (it.id == id) it.copy(locked = !c.locked) else it }) }
        showToast(if (!c.locked) "已在本机标记锁定" else "已取消本机锁定")
    }

    fun blockChat(id: String) {
        val c = chat(id) ?: return
        update { d -> d.copy(chats = d.chats.map { if (it.id == id) it.copy(blocked = true) else it }) }
        showToast("已在本机标记拉黑")
    }

    fun unblockChat(id: String) {
        update { d -> d.copy(chats = d.chats.map { if (it.id == id) it.copy(blocked = false) else it }) }
        showToast("已解除拉黑")
    }

    fun reportChat(id: String) {
        update { d -> d.copy(chats = d.chats.map { if (it.id == id) it.copy(reported = true) else it }) }
        showToast("已在本机标记举报")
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

    fun sendText(chatId: String, text: String) {
        val trimmed = text.trim()
        if (trimmed.isEmpty() || chat(chatId)?.blocked == true) return
        val message = Message(id = freshId("m"), from = "me", text = trimmed, time = nowTime())
        addMessage(chatId, message)
        drafts[chatId] = ""
        showToast("已保存到本机记录")
    }

    fun sendImage(chatId: String, variant: String) {
        if (chat(chatId)?.blocked == true) return
        val message = Message(
            id = freshId("m"), from = "me", type = "image", text = "本机图片",
            variant = variant, time = nowTime()
        )
        addMessage(chatId, message)
    }

    fun sendLocation(chatId: String) {
        showToast("尚未接入系统定位，未保存位置")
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
        val number = target.phone.filterNot { it.isWhitespace() || it in "()-" }
        if (number.isBlank()) {
            showToast("这个联系人还没有号码")
            return
        }
        if (!runCatching { context.startActivity(Intent(Intent.ACTION_DIAL, Uri.fromParts("tel", number, null)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }.isSuccess) {
            showToast("未找到系统拨号器")
            return
        }
        val log = CallLog(id = freshId("call"), chatId = target.id, title = target.name, phone = target.phone, dir = "dial", time = "刚刚")
        update { it.copy(calls = listOf(log) + it.calls) }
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
        call = null
    }

    fun clearCalls() {
        update { it.copy(calls = emptyList()) }
        showToast("通话记录已清除")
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
        data = emptyData()
        persist()
        stack = listOf(Screen.Tab(TabId.Chats))
        dismissTransientOverlays()
        storyIndex = null
        call = null
        chatSearch = ""
        showToast("本机数据已清除")
    }

    companion object {
        private const val KEY_STATE = "state_v2"
    }
}
