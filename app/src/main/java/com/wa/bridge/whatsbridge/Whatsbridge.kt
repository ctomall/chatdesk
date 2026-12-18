package com.wa.bridge.whatsbridge

// Wupp v1.1.2 JNI namespace. Only expose runtime flags; never initialize a client.
internal object Whatsbridge {
    private external fun nativeIsConnected(): Boolean
    private external fun nativeIsLoggedIn(): Boolean

    fun probe(): Pair<Boolean, Boolean> {
        check(com.ctomall.chatdesk.BuildConfig.BUILD_TYPE in setOf("bridge", "release"))
        System.loadLibrary("whatsbridge_rs")
        return nativeIsLoggedIn() to nativeIsConnected()
    }
}
