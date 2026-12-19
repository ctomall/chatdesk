package com.ctomall.chatdesk

/** Pure list-projection rules: archived state is real thread data and drafts override only the preview, not time. */
object ChatDeskThreadListPolicy {
    const val LEGACY_UNSUPPORTED = "[暂不支持的旧消息]"

    /** Returns a single-line draft indicator, or null when there is no non-whitespace draft. */
    fun draftPreview(draft: String?): String? {
        val clean = draft?.trim().orEmpty().replace(Regex("\\s+"), " ")
        if (clean.isEmpty()) return null
        return "草稿：${clean.take(80)}"
    }

    fun archivedCount(cache: ChatDeskBridgeCache): Int =
        cache.threads.count { it.archived && it.lastText != LEGACY_UNSUPPORTED }

    fun visibleThreads(cache: ChatDeskBridgeCache, query: String, nameOf: (String) -> String, archivedOnly: Boolean): List<ChatDeskThread> {
        val q = query.trim().lowercase()
        return cache.threads
            .filter { it.lastText != LEGACY_UNSUPPORTED }
            .filter { it.archived == archivedOnly }
            .filter { thread ->
                if (q.isEmpty()) true
                else {
                    val draft = draftPreview(cache.drafts[ChatDeskBridgeCacheOps.canonical(cache, thread.jid)]).orEmpty()
                    nameOf(thread.jid).lowercase().contains(q) || thread.lastText.lowercase().contains(q) ||
                        draft.lowercase().contains(q) || thread.jid.lowercase().contains(q)
                }
            }
            .sortedWith(compareByDescending<ChatDeskThread> { it.pinned > 0 }.thenByDescending { it.lastTimestamp })
    }
}
