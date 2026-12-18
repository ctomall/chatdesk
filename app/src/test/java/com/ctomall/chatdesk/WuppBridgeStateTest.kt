package com.ctomall.chatdesk

import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk=[34])
class WuppBridgeStateTest {
    @Test fun qrAndPairCodeAreRepresentedWithoutLoadingNativeLibrary() {
        var s = reduceWuppBridgeEvent(WuppBridgeState(), "QR", """{"code":"qr-demo-value"}""")
        assertEquals("qr", s.phase)
        assertEquals("qr-demo-value", s.qrCode)
        assertNull(s.pairCode)
        assertEquals(1, s.eventCount)
        s = reduceWuppBridgeEvent(s, "PAIR_CODE", """{"code":"ABCD1234"}""")
        assertEquals("pairCode", s.phase)
        assertEquals("ABCD1234", s.pairCode)
        assertNull(s.qrCode)
    }

    @Test fun pairingConnectionAndLogoutTransitions() {
        var s = WuppBridgeState(phase = "qr", qrCode = "q")
        s = reduceWuppBridgeEvent(s, "CONNECTION_STATE", """{"state":"PAIRED","ownJid":"123@s.whatsapp.net","isLoggedIn":false}""")
        assertEquals("paired", s.phase)
        assertNull(s.qrCode)
        assertEquals("123@s.whatsapp.net", s.ownJid)
        assertTrue(s.busy)
        s = reduceWuppBridgeEvent(s, "CONNECTION_STATE", """{"state":"CONNECTED","ownJid":"123@s.whatsapp.net","isLoggedIn":true}""")
        assertEquals("connected", s.phase)
        assertFalse(s.busy)
        assertEquals("123@s.whatsapp.net", s.ownJid)
        s = reduceWuppBridgeEvent(s, "CONNECTION_STATE", """{"state":"LOGGED_OUT"}""")
        assertEquals("loggedOut", s.phase)
        assertEquals("", s.ownJid)
        assertNull(s.qrCode)
    }

    @Test fun expiryFailureRateLimitAndUnknownEvents() {
        var s = WuppBridgeState(phase = "qr", qrCode = "q")
        s = reduceWuppBridgeEvent(s, "CONNECTION_STATE", """{"state":"QR_EXPIRED"}""")
        assertEquals("expired", s.phase)
        assertNull(s.qrCode)
        s = reduceWuppBridgeEvent(s, "CONNECTION_STATE", """{"state":"CONNECT_FAILURE","reason":"socket timeout"}""")
        assertEquals("error", s.phase)
        assertEquals("socket timeout", s.message)
        s = reduceWuppBridgeEvent(s, "CONNECTION_STATE", """{"state":"RATE_LIMITED","reason":"slow down"}""")
        assertEquals("error", s.phase)
        assertTrue(s.message.contains("slow down"))
        s = reduceWuppBridgeEvent(s, "SOME_FUTURE_EVENT", """{"x":1}""")
        assertEquals("error", s.phase)
        assertEquals(4, s.eventCount)
        s = reduceWuppBridgeEvent(s, "CONNECTION_STATE", """{"state":"CONNECTED","isLoggedIn":false,"ownJid":"a@lid"}""")
        assertEquals("paired", s.phase)
        assertTrue(s.busy)
    }
}
