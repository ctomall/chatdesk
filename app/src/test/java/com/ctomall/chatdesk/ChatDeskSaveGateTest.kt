package com.ctomall.chatdesk

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ChatDeskSaveGateTest {
    @Test fun onlyTheNewestRequestedSnapshotIsAllowedToWrite() {
        val gate = ChatDeskSaveGate()
        val first = gate.next()
        assertTrue(gate.isLatest(first))
        val second = gate.next()
        assertFalse("A delayed snapshot must not overwrite a newer requested snapshot", gate.isLatest(first))
        assertTrue(gate.isLatest(second))
        val third = gate.next()
        assertFalse(gate.isLatest(second))
        assertTrue(gate.isLatest(third))
        // A separate manager/session has an independent gate.
        val fresh = ChatDeskSaveGate()
        val token = fresh.next()
        assertTrue(fresh.isLatest(token))
    }
}
