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
    private external fun nativeSendTextMessage(
        chatJid: String, text: String, quotedId: String, quotedSender: String, quotedBody: String,
        mentionsCsv: String, ghostTyping: Boolean, linkPreviewJson: String, messageId: String, forwardingScore: Int
    ): String?
    private external fun nativeEditMessage(chatJid: String, messageId: String, newText: String)
    private external fun nativeRevokeMessage(chatJid: String, messageId: String)
    private external fun nativeSendReaction(chatJid: String, targetId: String, senderJid: String, fromMe: Boolean, emoji: String)
    private external fun nativeSendPoll(chatJid: String, question: String, optionsJson: String, multipleAnswers: Boolean): String?
    private external fun nativeVotePoll(pollId: String, optionsJson: String): String?
    private external fun nativeMarkReadManual(chatJid: String, senderJid: String, msgIdsCsv: String)
    private external fun nativeSendMediaMessage(
        chatJid: String, filePath: String, mimeType: String, caption: String, qualityMode: String,
        isVoiceNote: Boolean, durationSec: Int, waveformCsv: String, quotedId: String, quotedSender: String,
        quotedBody: String, messageId: String, forwardingScore: Int, reuseMediaFromId: String
    ): String?
    private external fun nativeRequestMediaDownload(chatJid: String, senderJid: String, msgId: String, tsMs: Long)
    private external fun nativeSyncContactsAndAvatars(filterCsv: String)
    private external fun nativeGetOwnProfileJson(): String?
    private external fun nativeFetchFullProfilePicture(jidStr: String): String?
    private external fun nativeSetOwnPushName(name: String)
    private external fun nativeSetOwnAbout(about: String)
    private external fun nativeSetContactBlocked(jidStr: String, blocked: Boolean)
    private external fun nativeGetGroupInfoJson(groupJid: String): String?
    private external fun nativeGetGroupParticipantsJson(groupJid: String): String?
    private external fun nativeSendStatusReply(authorJid: String, statusId: String, replyText: String, origType: String, origBody: String, isFromMe: Boolean)
    private external fun nativeSendStatusReaction(authorJid: String, statusId: String, emoji: String)
    private external fun nativeArchiveChat(chatJid: String, archived: Boolean)
    private external fun nativePinChat(chatJid: String, pinned: Boolean)
    private external fun nativeMuteChat(chatJid: String, muted: Boolean)
    private external fun nativeSetGhostPresence(enabled: Boolean)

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

    const val NOT_FORWARDED = -1

    fun sendTextMessage(
        chatJid: String, text: String, quotedId: String = "", quotedSender: String = "",
        quotedBody: String = "", messageId: String = "", forwardingScore: Int = NOT_FORWARDED
    ): String {
        if (!isNativeLoaded) return ""
        return nativeSendTextMessage(chatJid, text, quotedId, quotedSender, quotedBody, "", false, "", messageId, forwardingScore).orEmpty()
    }

    fun editMessage(chatJid: String, messageId: String, newText: String) {
        if (isNativeLoaded) nativeEditMessage(chatJid, messageId, newText)
    }

    fun revokeMessage(chatJid: String, messageId: String) {
        if (isNativeLoaded) nativeRevokeMessage(chatJid, messageId)
    }

    fun sendReaction(chatJid: String, targetId: String, senderJid: String, fromMe: Boolean, emoji: String) {
        if (isNativeLoaded) nativeSendReaction(chatJid, targetId, senderJid, fromMe, emoji)
    }

    fun sendPoll(chatJid: String, question: String, optionsJson: String, multipleAnswers: Boolean): String {
        if (!isNativeLoaded) return ""
        return nativeSendPoll(chatJid, question, optionsJson, multipleAnswers).orEmpty()
    }

    fun votePoll(pollId: String, optionsJson: String): String {
        if (!isNativeLoaded) return ""
        return nativeVotePoll(pollId, optionsJson).orEmpty()
    }

    fun markReadManual(chatJid: String, senderJid: String, msgIdsCsv: String) {
        if (isNativeLoaded) nativeMarkReadManual(chatJid, senderJid, msgIdsCsv)
    }

    fun sendMediaMessage(
        chatJid: String, filePath: String, mimeType: String, caption: String, qualityMode: String,
        isVoiceNote: Boolean, durationSec: Long, waveformCsv: String, quotedId: String = "",
        quotedSender: String = "", quotedBody: String = "", messageId: String = "",
        forwardingScore: Int = NOT_FORWARDED, reuseMediaFromId: String = ""
    ): String {
        if (!isNativeLoaded) return ""
        return nativeSendMediaMessage(
            chatJid, filePath, mimeType, caption, qualityMode, isVoiceNote,
            durationSec.coerceIn(0L, Int.MAX_VALUE.toLong()).toInt(), waveformCsv,
            quotedId, quotedSender, quotedBody, messageId, forwardingScore, reuseMediaFromId
        ).orEmpty()
    }

    fun requestMediaDownload(chatJid: String, senderJid: String, msgId: String, tsMs: Long) {
        if (isNativeLoaded) nativeRequestMediaDownload(chatJid, senderJid, msgId, tsMs)
    }

    fun syncContactsAndAvatars(filterCsv: String = "") {
        if (isNativeLoaded) nativeSyncContactsAndAvatars(filterCsv)
    }

    fun getOwnProfileJson(): String = if (isNativeLoaded) nativeGetOwnProfileJson().orEmpty() else ""

    fun fetchFullProfilePicture(jid: String): String = if (isNativeLoaded) nativeFetchFullProfilePicture(jid).orEmpty() else ""

    fun setOwnPushName(name: String) {
        if (isNativeLoaded) nativeSetOwnPushName(name)
    }

    fun setOwnAbout(about: String) {
        if (isNativeLoaded) nativeSetOwnAbout(about)
    }

    fun setContactBlocked(jid: String, blocked: Boolean) {
        if (isNativeLoaded) nativeSetContactBlocked(jid, blocked)
    }

    fun getGroupInfoJson(groupJid: String): String = if (isNativeLoaded) nativeGetGroupInfoJson(groupJid).orEmpty() else ""

    fun getGroupParticipantsJson(groupJid: String): String = if (isNativeLoaded) nativeGetGroupParticipantsJson(groupJid).orEmpty() else ""

    fun sendStatusReply(authorJid: String, statusId: String, replyText: String, origType: String, origBody: String, isFromMe: Boolean) {
        if (isNativeLoaded) nativeSendStatusReply(authorJid, statusId, replyText, origType, origBody, isFromMe)
    }

    fun sendStatusReaction(authorJid: String, statusId: String, emoji: String) {
        if (isNativeLoaded) nativeSendStatusReaction(authorJid, statusId, emoji)
    }

    fun archiveChat(chatJid: String, archived: Boolean) {
        if (isNativeLoaded) nativeArchiveChat(chatJid, archived)
    }

    fun pinChat(chatJid: String, pinned: Boolean) {
        if (isNativeLoaded) nativePinChat(chatJid, pinned)
    }

    fun muteChat(chatJid: String, muted: Boolean) {
        if (isNativeLoaded) nativeMuteChat(chatJid, muted)
    }

    fun setGhostPresence(enabled: Boolean) {
        if (isNativeLoaded) nativeSetGhostPresence(enabled)
    }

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
