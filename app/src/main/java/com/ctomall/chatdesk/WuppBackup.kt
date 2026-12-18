package com.ctomall.chatdesk

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/** Local plaintext backup of the real Wupp UI cache (messages, contacts, groups, statuses, drafts are not included). */
object WuppBackup {
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }

    @Serializable
    private data class Envelope(
        val formatVersion: Int = 1,
        val exportedAt: Long = 0L,
        val appVersion: String = "",
        val data: WuppData = WuppData()
    )

    fun encode(data: WuppData, exportedAt: Long = System.currentTimeMillis()): String {
        val snapshot = data.copy(syncing = false, syncProgress = 0)
        return json.encodeToString(Envelope.serializer(), Envelope(formatVersion = 1, exportedAt = exportedAt, appVersion = BuildConfig.VERSION_NAME, data = snapshot))
    }

    fun decode(text: String): Result<WuppData> = runCatching {
        require(text.isNotBlank()) { "备份文件为空" }
        val env = json.decodeFromString(Envelope.serializer(), text)
        require(env.formatVersion == 1) { "不支持的备份格式版本：${env.formatVersion}" }
        env.data.copy(syncing = false, syncProgress = 0, syncType = "")
    }

    fun summary(data: WuppData): String {
        val messages = data.messages.values.sumOf { it.size }
        val statuses = data.statuses.size
        return "会话 ${data.chats.size} · 消息 $messages · 联系人 ${data.contacts.size} · 群组 ${data.groups.size} · 频道 ${data.channels.size} · 状态 $statuses"
    }
}
