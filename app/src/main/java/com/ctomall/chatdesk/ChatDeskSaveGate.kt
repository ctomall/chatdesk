package com.ctomall.chatdesk

/**
 * Orders asynchronous cache writes. Each save() takes the next token; when a write reaches the I/O lock it is
 * skipped if a newer snapshot has already been requested, so a stale snapshot can never overwrite newer state.
 */
class ChatDeskSaveGate {
    private var generation = 0L

    @Synchronized
    fun next(): Long {
        generation += 1L
        return generation
    }

    @Synchronized
    fun isLatest(token: Long): Boolean = token == generation
}
