package com.ctomall.chatdesk

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.core.content.FileProvider
import java.io.File
import java.io.FileOutputStream

/**
 * Wupp v1.1.2 publishes statuses by handing a share intent to the official WhatsApp app,
 * not by posting through the protocol bridge. ChatDesk mirrors that behavior.
 */
object WuppStatusShare {
    private val packages = listOf("com.whatsapp", "com.whatsapp.w4b")

    internal fun textStatusIntent(text: String): Intent = Intent(Intent.ACTION_SEND).apply {
        type = "text/plain"
        putExtra(Intent.EXTRA_TEXT, text)
    }

    internal fun mediaStatusIntent(uri: Uri, mimeType: String, caption: String): Intent = Intent(Intent.ACTION_SEND).apply {
        type = mimeType
        putExtra(Intent.EXTRA_STREAM, uri)
        if (caption.isNotBlank()) putExtra(Intent.EXTRA_TEXT, caption)
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }

    fun shareTextStatus(context: Context, text: String): Boolean {
        if (text.isBlank()) return false
        return dispatch(context, textStatusIntent(text.trim()))
    }

    fun shareMediaStatus(context: Context, sourceUri: Uri, mimeType: String, caption: String): Boolean {
        val safeMime = mimeType.takeIf { it.isNotBlank() && it != "application/octet-stream" } ?: "image/*"
        val shareUri = runCatching {
            val ext = when {
                safeMime.startsWith("video/") -> "mp4"
                safeMime.contains("png") -> "png"
                safeMime.contains("webp") -> "webp"
                safeMime.contains("gif") -> "gif"
                else -> "jpg"
            }
            val tmp = File(context.cacheDir, "status_share_${System.currentTimeMillis()}.$ext")
            context.contentResolver.openInputStream(sourceUri)?.use { input ->
                FileOutputStream(tmp).use { output -> input.copyTo(output) }
            } ?: return@runCatching sourceUri
            if (tmp.length() > 0L) FileProvider.getUriForFile(context, "${BuildConfig.APPLICATION_ID}.fileprovider", tmp) else sourceUri
        }.getOrDefault(sourceUri)
        return dispatch(context, mediaStatusIntent(shareUri, safeMime, caption.trim()))
    }

    private fun dispatch(context: Context, base: Intent): Boolean {
        for (pkg in packages) {
            try {
                context.startActivity(Intent(base).setPackage(pkg))
                return true
            } catch (_: ActivityNotFoundException) {
                // Try WhatsApp Business or fall back to chooser.
            } catch (_: SecurityException) {
            }
        }
        runCatching { context.startActivity(Intent.createChooser(base, "分享状态到 WhatsApp")) }
        return false
    }
}
