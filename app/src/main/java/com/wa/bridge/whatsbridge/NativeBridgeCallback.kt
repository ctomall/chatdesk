package com.wa.bridge.whatsbridge

/**
 * Called from the Rust bridge's JVM-attached event pump thread.
 * Keep this interface exactly in this package: the native library looks up `onJsonEvent` on it.
 */
fun interface NativeBridgeCallback {
    fun onJsonEvent(eventType: String, payloadJson: String)
}
