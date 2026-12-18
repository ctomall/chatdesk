package com.wa.bridge.whatsbridge

/**
 * JNI surface of Wupp v1.1.2's MIT-licensed `libwhatsbridge_rs.so`.
 * ChatDesk ships the unmodified library. This first stage exposes only the session
 * lifecycle that the linking screen needs; later stages add message/media JNI methods.
 */
internal object Whatsbridge {
    @Volatile
    var isNativeLoaded: Boolean = false
        private set

    @Volatile
    var nativeLoadError: Throwable? = null
        private set

    init {
        try {
            System.loadLibrary("whatsbridge_rs")
            isNativeLoaded = true
        } catch (t: Throwable) {
            nativeLoadError = t
            isNativeLoaded = false
        }
    }

    private external fun nativeInitClient(filesDir: String, callback: NativeBridgeCallback)
    private external fun nativeConnectClient()
    private external fun nativeDisconnectClient()
    private external fun nativeShutdownClient()
    private external fun nativeResetSocket()
    private external fun nativeReconnectAfterNetworkSwitch(): Boolean
    private external fun nativeLogoutClient()
    private external fun nativeIsLoggedIn(): Boolean
    private external fun nativeIsConnected(): Boolean
    private external fun nativeGetOwnJID(): String?
    private external fun nativePairWithPhoneNumber(phone: String): String?
    private external fun nativeGenerateMessageId(): String?

    fun initialize(filesDir: String, callback: NativeBridgeCallback) {
        check(isNativeLoaded) { nativeLoadError?.message ?: "原生协议桥未加载" }
        nativeInitClient(filesDir, callback)
    }

    fun connect() {
        if (isNativeLoaded) nativeConnectClient()
    }

    fun disconnect() {
        if (isNativeLoaded) nativeDisconnectClient()
    }

    fun shutdown() {
        if (isNativeLoaded) nativeShutdownClient()
    }

    fun resetSocket() {
        if (isNativeLoaded) nativeResetSocket()
    }

    fun reconnectAfterNetworkSwitch(): Boolean = isNativeLoaded && nativeReconnectAfterNetworkSwitch()

    fun logout() {
        if (isNativeLoaded) nativeLogoutClient()
    }

    fun isLoggedIn(): Boolean = isNativeLoaded && nativeIsLoggedIn()

    fun isConnected(): Boolean = isNativeLoaded && nativeIsConnected()

    fun ownJid(): String = if (isNativeLoaded) nativeGetOwnJID().orEmpty() else ""

    fun pairWithPhoneNumber(phone: String): String = if (isNativeLoaded) nativePairWithPhoneNumber(phone).orEmpty() else ""

    fun generateMessageId(): String = if (isNativeLoaded) nativeGenerateMessageId().orEmpty() else ""

    /**
     * Safe read of the native runtime flags. It initializes nothing: before `initialize`
     * both values are false. Kept for the existing instrumented bridge smoke test.
     */
    fun probe(): Pair<Boolean, Boolean> {
        check(com.ctomall.chatdesk.BuildConfig.BUILD_TYPE in setOf("bridge", "release"))
        if (!isNativeLoaded) throw (nativeLoadError ?: LinkageError("whatsbridge_rs unavailable"))
        return nativeIsLoggedIn() to nativeIsConnected()
    }
}
