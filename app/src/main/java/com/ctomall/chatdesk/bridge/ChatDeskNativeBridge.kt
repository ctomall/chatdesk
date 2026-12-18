package com.ctomall.chatdesk.bridge

/**
 * JNI surface for ChatDesk's own Rust crate (`rust/chatdesk-bridge` → `libchatdesk_bridge.so`).
 * The library is built from ChatDesk source over the MIT whatsapp-rust client library.
 */
object ChatDeskNativeBridge {
    @Volatile
    var isLoaded: Boolean = false
        private set
    @Volatile
    var loadError: Throwable? = null
        private set

    init {
        try {
            System.loadLibrary("chatdesk_bridge")
            isLoaded = true
        } catch (t: Throwable) {
            loadError = t
            isLoaded = false
        }
    }

    private external fun nativeVersion(): String
    private external fun nativeInit(filesDir: String, listener: BridgeEventListener): Boolean
    private external fun nativeConnect()
    private external fun nativeRequestPairCode(phone: String)
    private external fun nativeDisconnect()
    private external fun nativeShutdown()
    private external fun nativeIsConnected(): Boolean
    private external fun nativeIsLoggedIn(): Boolean
    private external fun nativeOwnJid(): String?
    private external fun nativeSendTextMessage(chatJid: String, text: String): String?

    fun version(): String = if (isLoaded) runCatching { nativeVersion() }.getOrDefault("") else ""
    fun init(filesDir: String, listener: BridgeEventListener): Boolean =
        isLoaded && runCatching { nativeInit(filesDir, listener) }.getOrDefault(false)
    fun connect() { if (isLoaded) runCatching { nativeConnect() } }
    fun requestPairCode(phone: String) { if (isLoaded) runCatching { nativeRequestPairCode(phone) } }
    fun disconnect() { if (isLoaded) runCatching { nativeDisconnect() } }
    fun shutdown() { if (isLoaded) runCatching { nativeShutdown() } }
    fun isConnected(): Boolean = isLoaded && runCatching { nativeIsConnected() }.getOrDefault(false)
    fun isLoggedIn(): Boolean = isLoaded && runCatching { nativeIsLoggedIn() }.getOrDefault(false)
    fun ownJid(): String = if (isLoaded) runCatching { nativeOwnJid() }.getOrNull().orEmpty() else ""
    fun sendTextMessage(chatJid: String, text: String): String? =
        if (isLoaded) runCatching { nativeSendTextMessage(chatJid, text) }.getOrNull() else null
}
