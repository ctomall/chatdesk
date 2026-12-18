package com.ctomall.chatdesk

import com.wa.bridge.whatsbridge.Whatsbridge
import org.junit.Assert.assertEquals
import org.junit.Test

class BridgeTest {
    @Test fun loadAndCheckOfflineState() {
        repeat(2) { assertEquals(false to false, Whatsbridge.probe()) }
    }
}
