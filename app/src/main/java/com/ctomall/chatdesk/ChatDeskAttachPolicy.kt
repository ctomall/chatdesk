package com.ctomall.chatdesk

import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** A prepared outbound item shown for confirmation before any bridge send is attempted. */
sealed interface ChatDeskPendingAttachment {
    data class Media(
        val kind: String, val path: String, val name: String, val mimeType: String,
        val sizeBytes: Long, val durationSeconds: Int, val caption: String
    ) : ChatDeskPendingAttachment
    data class Contact(val name: String, val phone: String) : ChatDeskPendingAttachment
    data class Location(val latitude: Double, val longitude: Double, val timeMillis: Long, val accuracyMeters: Double?) : ChatDeskPendingAttachment
}

object ChatDeskAttachmentPolicy {
    private fun bytesLabel(bytes: Long): String = when {
        bytes <= 0L -> "大小未知"
        bytes >= 1024L * 1024L -> String.format(Locale.ROOT, "%.1f MB", bytes / (1024.0 * 1024.0))
        bytes >= 1024L -> String.format(Locale.ROOT, "%.1f KB", bytes / 1024.0)
        else -> "$bytes B"
    }

    fun mediaSummary(item: ChatDeskPendingAttachment.Media): String {
        val label = when (item.kind.uppercase()) {
            "IMAGE" -> "图片"
            "VIDEO" -> "视频"
            else -> "文件"
        }
        val size = bytesLabel(item.sizeBytes)
        val extra = if (item.kind.uppercase() == "VIDEO" && item.durationSeconds > 0) " · ${item.durationSeconds} 秒" else ""
        val caption = if (item.kind.uppercase() == "DOCUMENT" || item.caption.isNotBlank()) "\n说明：${item.caption.ifBlank { "（无）" }}" else ""
        return "$label：${item.name.ifBlank { label }} · $size$extra$caption"
    }

    fun contactSummary(item: ChatDeskPendingAttachment.Contact): String =
        if (item.name.isBlank()) "名片内容为空，不能发送"
        else if (item.phone.isBlank()) "名片：${item.name}\n只有姓名，没有电话号码（不读取更多通讯录字段）。"
        else "名片：${item.name}\n电话：${item.phone}"

    /** Explicitly shows when the coordinates are only a last-known position; never calls stale data "current". */
    fun locationSummary(item: ChatDeskPendingAttachment.Location, nowMillis: Long = System.currentTimeMillis()): String {
        val timePart = when {
            item.timeMillis <= 0L -> "定位时间未知"
            else -> {
                val time = SimpleDateFormat("MM-dd HH:mm", Locale.getDefault()).format(Date(item.timeMillis))
                val ageMinutes = ((nowMillis - item.timeMillis).coerceAtLeast(0L)) / 60000L
                if (ageMinutes > 10L) "上次已知位置 · $time（约 $ageMinutes 分钟前，可能不是当前位置）" else "定位时间：$time"
            }
        }
        val accuracy = item.accuracyMeters?.takeIf { it > 0.0 && it.isFinite() }?.let { " · 精度约 ±${it.toInt()} 米" }.orEmpty()
        return "${String.format(Locale.ROOT, "%.5f, %.5f", item.latitude, item.longitude)}\n$timePart$accuracy"
    }

    fun summary(item: ChatDeskPendingAttachment, nowMillis: Long = System.currentTimeMillis()): String = when (item) {
        is ChatDeskPendingAttachment.Media -> mediaSummary(item)
        is ChatDeskPendingAttachment.Contact -> contactSummary(item)
        is ChatDeskPendingAttachment.Location -> locationSummary(item, nowMillis)
    }

    /** Returns a user-facing reason when the prepared item must not be sent, otherwise null. */
    fun blockReason(item: ChatDeskPendingAttachment, connected: Boolean): String? = when {
        !connected -> "尚未连接 WhatsApp，尚未发送"
        item is ChatDeskPendingAttachment.Contact && item.name.isBlank() -> "名片姓名为空，尚未发送"
        item is ChatDeskPendingAttachment.Media && item.path.isBlank() -> "文件不可用，尚未发送"
        item is ChatDeskPendingAttachment.Location && (item.latitude == 0.0 && item.longitude == 0.0) -> "位置没有有效坐标，尚未发送"
        else -> null
    }
}
