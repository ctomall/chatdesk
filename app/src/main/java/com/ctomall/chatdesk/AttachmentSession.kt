package com.ctomall.chatdesk

import java.io.File

/** A picker result belongs to one mounted conversation AND one account, never just a display name. */
internal class AttachmentSession(val account: String, val chat: String) {
    private var active = true
    fun close() { active = false }
    fun accepts(accountNow: String, chatNow: String): Boolean = active && account == accountNow && chat == chatNow
}

/** Only remove our staged copy; never delete an arbitrary source path or user document. */
internal fun discardStagedAttachment(cacheDir: File, path: String): Boolean {
    if (path.isBlank()) return false
    return runCatching {
        val root = File(cacheDir, "chatdesk_out").canonicalFile
        val file = File(path).canonicalFile
        if (file.parentFile != root || !file.isFile) false else file.delete()
    }.getOrDefault(false)
}
