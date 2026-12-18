package com.ctomall.chatdesk.bridge

/**
 * ChatDesk-owned bridge callback. Event type + envelope JSON are defined by ChatDesk,
 * never by another client implementation.
 */
fun interface BridgeEventListener {
    fun onEvent(eventType: String, envelopeJson: String)
}
