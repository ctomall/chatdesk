package com.ctomall.chatdesk

import java.util.Locale

data class BridgeMediaTask(val state: String, val message: String = "", val unavailable: Boolean = false)

enum class BridgeMediaState { READY, CHECKING, DOWNLOADABLE, DOWNLOADING, FAILED, UNAVAILABLE }

data class BridgeMediaUi(
    val state: BridgeMediaState,
    val message: String = "",
    val actionLabel: String = "",
    val sizeLabel: String = ""
)

/**
 * Pure presentation rules for media bubbles. A file that exists on disk is always ready; otherwise the bubble
 * either offers exactly one direct download action, shows progress, offers retry after a transient failure, or
 * explains why there is nothing downloadable (for example a history summary without raw media metadata).
 */
object ChatDeskMediaPolicy {
    val TYPES = setOf("IMAGE", "AUDIO", "DOCUMENT", "VIDEO", "STICKER")

    fun key(chatJid: String, messageId: String): String = "$chatJid\u001f$messageId"

    private fun formatBytes(bytes: Long): String = when {
        bytes <= 0L -> ""
        bytes >= 1024L * 1024L -> String.format(Locale.ROOT, "%.1f MB", bytes / (1024.0 * 1024.0))
        bytes >= 1024L -> String.format(Locale.ROOT, "%.1f KB", bytes / 1024.0)
        else -> "$bytes B"
    }

    fun defaultFailure(kind: String): String = when (kind.uppercase()) {
        "IMAGE" -> "图片下载失败，请重试"
        "AUDIO" -> "语音下载失败，请重试"
        "DOCUMENT" -> "文件下载失败，请重试"
        "VIDEO" -> "视频下载失败，请重试"
        "STICKER" -> "贴纸下载失败，请重试"
        else -> "下载失败，请重试"
    }

    fun unavailableMessage(kind: String, localFileMissing: Boolean = false): String = when {
        kind.uppercase() == "DOCUMENT" -> if (localFileMissing) "本地文件已失效，且当前没有下载资料，可请对方重发" else "文件已失效或当前没有下载资料，可请对方重发"
        localFileMissing -> "本地文件已失效，且当前没有下载资料，可请对方重发"
        else -> "当前没有下载资料，可请对方重发"
    }

    fun presentation(
        line: ChatDeskLine,
        chatJid: String,
        fileExists: Boolean,
        availability: Boolean?,
        task: BridgeMediaTask?
    ): BridgeMediaUi? {
        val type = line.msgType.uppercase()
        if (type !in TYPES || line.deleted || line.id.isBlank()) return null
        // Own outbound media is local; if its local file disappeared there is no remote download to offer.
        if (line.fromMe) return if (fileExists) BridgeMediaUi(BridgeMediaState.READY) else null
        if (fileExists) return BridgeMediaUi(BridgeMediaState.READY)
        if (task?.state == "DOWNLOADING") return BridgeMediaUi(BridgeMediaState.DOWNLOADING, message = "下载中…")
        if (task?.state == "FAILED") {
            return if (task.unavailable) BridgeMediaUi(BridgeMediaState.UNAVAILABLE, message = task.message.ifBlank { unavailableMessage(type) })
            else BridgeMediaUi(BridgeMediaState.FAILED, message = task.message.ifBlank { defaultFailure(type) }, actionLabel = "重试")
        }
        val localMissing = line.mediaPath.isNotBlank()
        if (localMissing) {
            if (availability == false) return BridgeMediaUi(BridgeMediaState.UNAVAILABLE, message = unavailableMessage(type, localFileMissing = true))
            return BridgeMediaUi(BridgeMediaState.FAILED, message = "本地文件已失效", actionLabel = "重新下载")
        }
        return when (availability) {
            true -> BridgeMediaUi(BridgeMediaState.DOWNLOADABLE, actionLabel = "下载", sizeLabel = formatBytes(line.fileSize))
            false -> BridgeMediaUi(BridgeMediaState.UNAVAILABLE, message = unavailableMessage(type))
            null -> BridgeMediaUi(BridgeMediaState.CHECKING, message = "正在检查下载资料…")
        }
    }
}
