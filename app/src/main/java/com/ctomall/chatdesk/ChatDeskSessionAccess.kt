package com.ctomall.chatdesk

data class ChatDeskSessionCandidate(
    val jid: String,
    val name: String,
    val subtitle: String,
    val isGroup: Boolean,
    val hasThread: Boolean
)

/**
 * Pure rules for the v4.31 "new conversation" sheet. The local workspace and the WhatsApp bridge are separate
 * destinations: nothing here turns a local contact into a WhatsApp recipient or guesses identity from a name.
 */
object ChatDeskNewChatPolicy {
    const val PHONE_HINT = "+8613800000000"

    /** Returns international digits (7..15, first digit non-zero) or null. Formatting separators are ignored. */
    fun normalizePhone(raw: String): String? {
        val trimmed = raw.trim()
        val body = trimmed.removePrefix("+")
        val digits = buildString {
            for (ch in body) {
                when {
                    ch in '0'..'9' -> append(ch)
                    ch.isWhitespace() || ch == '-' || ch == '(' || ch == ')' -> Unit
                    else -> return null
                }
            }
        }
        if (digits.length !in 7..15 || digits.startsWith('0')) return null
        return digits
    }

    fun displayPhone(digits: String): String = "+$digits"

    fun jidSubtitle(jid: String): String = when {
        jid.endsWith("@g.us") -> "群聊"
        jid.endsWith("@s.whatsapp.net") -> "+" + jid.substringBefore('@')
        jid.endsWith("@lid") -> "WhatsApp 联系人"
        else -> jid
    }

    /**
     * Searchable destinations from the current account's own cache: existing WhatsApp threads first, then synced
     * contact names that do not yet have a thread. Contact names are used only as labels, never as identity proof.
     */
    fun candidates(cache: ChatDeskBridgeCache, query: String): List<ChatDeskSessionCandidate> {
        val q = query.trim().lowercase()
        val byJid = LinkedHashMap<String, ChatDeskSessionCandidate>()
        val threads = cache.threads.filter { it.jid != "status@broadcast" }.sortedByDescending { it.lastTimestamp }
        for (thread in threads) {
            val jid = ChatDeskBridgeCacheOps.canonical(cache, thread.jid)
            if (jid == cache.ownJid || jid.endsWith("@newsletter")) continue
            val name = cache.contactNames[jid]?.takeIf { it.isNotBlank() }
                ?: thread.name.takeIf { it.isNotBlank() && !ChatDeskBridgeCacheOps.isFallbackName(it) }
                ?: ChatDeskBridgeCacheOps.shortBridgeJid(jid)
            val subtitle = when {
                jid.endsWith("@g.us") -> "群聊 · ${thread.lastText.take(40)}".trimEnd(' ', '·')
                else -> jidSubtitle(jid)
            }
            byJid[jid] = ChatDeskSessionCandidate(jid, name, subtitle, jid.endsWith("@g.us"), true)
        }
        for ((rawJid, name) in cache.contactNames) {
            if (name.isBlank() || ChatDeskBridgeCacheOps.isFallbackName(name)) continue
            val jid = ChatDeskBridgeCacheOps.canonical(cache, rawJid)
            if (jid == cache.ownJid || jid == "status@broadcast" || jid.endsWith("@newsletter") || jid.endsWith("@g.us")) continue
            if (byJid.containsKey(jid)) {
                val existing = byJid[jid]!!
                if (existing.name.startsWith("联系人") || existing.name.startsWith("群组")) byJid[jid] = existing.copy(name = name)
                continue
            }
            byJid[jid] = ChatDeskSessionCandidate(jid, name, jidSubtitle(jid), false, false)
        }
        val all = byJid.values.toList()
        if (q.isEmpty()) return all.filter { it.hasThread }.take(8)
        return all.filter { candidate ->
            candidate.name.lowercase().contains(q) || candidate.jid.lowercase().contains(q) ||
                candidate.jid.substringBefore('@').contains(q.trimStart('+'))
        }.take(20)
    }
}
