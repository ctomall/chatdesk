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
    private external fun nativeSendReaction(chatJid: String, messageId: String, fromMe: Boolean, senderJid: String, emoji: String): Boolean
    private external fun nativeEditMessage(chatJid: String, messageId: String, newText: String): Boolean
    private external fun nativeRevokeMessage(chatJid: String, messageId: String): Boolean
    private external fun nativeSendImage(chatJid: String, filePath: String, caption: String, mimeType: String): String?
    private external fun nativeDownloadImage(chatJid: String, messageId: String, outPath: String): Boolean
    private external fun nativeSendDocument(chatJid: String, filePath: String, fileName: String, mimeType: String, caption: String): String?
    private external fun nativeSendAudio(chatJid: String, filePath: String, mimeType: String, durationSeconds: Int): String?
    private external fun nativeDownloadAudio(chatJid: String, messageId: String, outPath: String): Boolean
    private external fun nativeDownloadDocument(chatJid: String, messageId: String, outPath: String): Boolean
    private external fun nativeSendVideo(chatJid: String, filePath: String, caption: String, mimeType: String, durationSeconds: Int): String?
    private external fun nativeDownloadVideo(chatJid: String, messageId: String, outPath: String): Boolean
    private external fun nativeDownloadSticker(chatJid: String, messageId: String, outPath: String): Boolean
    private external fun nativeSendLocation(chatJid: String, latitude: Double, longitude: Double, name: String): String?
    private external fun nativeSendContact(chatJid: String, displayName: String, phone: String): String?
    private external fun nativeSendPoll(chatJid: String, question: String, optionsText: String, selectableCount: Int): String?
    private external fun nativeVotePoll(requestId: String, chatJid: String, messageId: String, optionsText: String): Boolean
    private external fun nativeMarkRead(chatJid: String, idsText: String): Boolean
    private external fun nativeMarkGroupRead(chatJid: String, entriesText: String): Int
    private external fun nativeMarkPlayed(chatJid: String, messageId: String, senderJid: String): Boolean
    private external fun nativeResolvePhone(requestId: String, rawPhone: String): Boolean
    private external fun nativeMediaAvailable(chatJid: String, messageId: String): Boolean
    private external fun nativeChatAction(requestId: String, chatJid: String, action: String): Boolean
    private external fun nativeBlockContact(requestId: String, chatJid: String, block: Boolean): Boolean
    private external fun nativeBlockingState(requestId: String, chatJid: String): Boolean
    private external fun nativeSetPushName(requestId: String, name: String): Boolean
    private external fun nativeSetAboutText(requestId: String, text: String): Boolean
    private external fun nativeReportSpam(requestId: String, chatJid: String, messageId: String, senderJid: String, timestampMillis: Long, flow: String): Boolean
    private external fun nativeSaveContact(requestId: String, jid: String, fullName: String, firstName: String): Boolean
    private external fun nativeGroupInfo(requestId: String, groupJid: String): Boolean
    private external fun nativeGroupList(requestId: String): Boolean
    private external fun nativeCreateGroup(requestId: String, subject: String, participantsText: String): Boolean
    private external fun nativeGroupAction(requestId: String, groupJid: String, action: String, payload: String): Boolean
    private external fun nativeFetchPeerInfo(requestId: String, jid: String): Boolean
    private external fun nativeSubscribePresence(jid: String): Boolean
    private external fun nativeSendChatState(chatJid: String, state: String): Boolean
    private external fun nativeLabelsView(requestId: String): Boolean
    private external fun nativeLabelAction(requestId: String, action: String, labelId: String, chatJid: String, name: String): Boolean
    private external fun nativeStarMessage(requestId: String, chatJid: String, messageId: String, fromMe: Boolean, senderJid: String, star: Boolean): Boolean
    private external fun nativeSendTextQuoted(chatJid: String, text: String, quotedId: String): String?
    private external fun nativeFetchPrivacy(requestId: String): Boolean
    private external fun nativeSetPrivacy(requestId: String, category: String, value: String): Boolean
    private external fun nativeSetEphemeral(requestId: String, chatJid: String, seconds: Int): Boolean
    private external fun nativeSetDefaultEphemeral(requestId: String, seconds: Int): Boolean
    private external fun nativeSetLinkPreviews(requestId: String, disabled: Boolean): Boolean
    private external fun nativeFetchAvatar(requestId: String, jid: String): Boolean
    private external fun nativeMarkStatusViewed(requestId: String, messageId: String, senderJid: String): Boolean
    private external fun nativeSendStatusText(requestId: String, text: String, background: Long, recipientsText: String): Boolean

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
    fun sendReaction(chatJid: String, messageId: String, fromMe: Boolean, senderJid: String, emoji: String): Boolean =
        isLoaded && runCatching { nativeSendReaction(chatJid, messageId, fromMe, senderJid, emoji) }.getOrDefault(false)
    fun editMessage(chatJid: String, messageId: String, newText: String): Boolean =
        isLoaded && runCatching { nativeEditMessage(chatJid, messageId, newText) }.getOrDefault(false)
    fun revokeMessage(chatJid: String, messageId: String): Boolean =
        isLoaded && runCatching { nativeRevokeMessage(chatJid, messageId) }.getOrDefault(false)
    fun sendImage(chatJid: String, filePath: String, caption: String, mimeType: String): String? =
        if (isLoaded) runCatching { nativeSendImage(chatJid, filePath, caption, mimeType) }.getOrNull() else null
    fun downloadImage(chatJid: String, messageId: String, outPath: String): Boolean =
        isLoaded && runCatching { nativeDownloadImage(chatJid, messageId, outPath) }.getOrDefault(false)
    fun sendDocument(chatJid: String, filePath: String, fileName: String, mimeType: String, caption: String): String? =
        if (isLoaded) runCatching { nativeSendDocument(chatJid, filePath, fileName, mimeType, caption) }.getOrNull() else null
    fun sendAudio(chatJid: String, filePath: String, mimeType: String, durationSeconds: Int): String? =
        if (isLoaded) runCatching { nativeSendAudio(chatJid, filePath, mimeType, durationSeconds) }.getOrNull() else null
    fun downloadAudio(chatJid: String, messageId: String, outPath: String): Boolean =
        isLoaded && runCatching { nativeDownloadAudio(chatJid, messageId, outPath) }.getOrDefault(false)
    fun downloadDocument(chatJid: String, messageId: String, outPath: String): Boolean =
        isLoaded && runCatching { nativeDownloadDocument(chatJid, messageId, outPath) }.getOrDefault(false)
    fun sendVideo(chatJid: String, filePath: String, caption: String, mimeType: String, durationSeconds: Int): String? =
        if (isLoaded) runCatching { nativeSendVideo(chatJid, filePath, caption, mimeType, durationSeconds) }.getOrNull() else null
    fun downloadVideo(chatJid: String, messageId: String, outPath: String): Boolean =
        isLoaded && runCatching { nativeDownloadVideo(chatJid, messageId, outPath) }.getOrDefault(false)
    fun downloadSticker(chatJid: String, messageId: String, outPath: String): Boolean =
        isLoaded && runCatching { nativeDownloadSticker(chatJid, messageId, outPath) }.getOrDefault(false)
    fun sendLocation(chatJid: String, latitude: Double, longitude: Double, name: String): String? =
        if (isLoaded) runCatching { nativeSendLocation(chatJid, latitude, longitude, name) }.getOrNull() else null
    fun sendContact(chatJid: String, displayName: String, phone: String): String? =
        if (isLoaded) runCatching { nativeSendContact(chatJid, displayName, phone) }.getOrNull() else null
    fun sendPoll(chatJid: String, question: String, optionsText: String, selectableCount: Int): String? =
        if (isLoaded) runCatching { nativeSendPoll(chatJid, question, optionsText, selectableCount) }.getOrNull() else null
    fun votePoll(requestId: String, chatJid: String, messageId: String, optionsText: String): Boolean =
        isLoaded && requestId.isNotBlank() && chatJid.isNotBlank() && messageId.isNotBlank() &&
            runCatching { nativeVotePoll(requestId, chatJid, messageId, optionsText) }.getOrDefault(false)
    fun markRead(chatJid: String, ids: List<String>): Boolean =
        isLoaded && ids.isNotEmpty() && runCatching { nativeMarkRead(chatJid, ids.joinToString("\n")) }.getOrDefault(false)
    fun markGroupRead(chatJid: String, entries: List<Pair<String, String>>): Int =
        if (!isLoaded || entries.isEmpty()) 0 else runCatching { nativeMarkGroupRead(chatJid, entries.joinToString("\n") { "${it.first}|${it.second}" }) }.getOrDefault(0)
    fun markPlayed(chatJid: String, messageId: String, senderJid: String): Boolean =
        isLoaded && messageId.isNotBlank() && runCatching { nativeMarkPlayed(chatJid, messageId, senderJid) }.getOrDefault(false)
    fun resolvePhone(requestId: String, rawPhone: String): Boolean =
        isLoaded && requestId.isNotBlank() && runCatching { nativeResolvePhone(requestId, rawPhone) }.getOrDefault(false)
    fun mediaAvailable(chatJid: String, messageId: String): Boolean =
        isLoaded && chatJid.isNotBlank() && messageId.isNotBlank() && runCatching { nativeMediaAvailable(chatJid, messageId) }.getOrDefault(false)
    fun chatAction(requestId: String, chatJid: String, action: String): Boolean =
        isLoaded && requestId.isNotBlank() && chatJid.isNotBlank() && action.isNotBlank() && runCatching { nativeChatAction(requestId, chatJid, action) }.getOrDefault(false)
    fun blockContact(requestId: String, chatJid: String, block: Boolean): Boolean =
        isLoaded && requestId.isNotBlank() && chatJid.isNotBlank() && runCatching { nativeBlockContact(requestId, chatJid, block) }.getOrDefault(false)
    fun blockingState(requestId: String, chatJid: String): Boolean =
        isLoaded && requestId.isNotBlank() && chatJid.isNotBlank() && runCatching { nativeBlockingState(requestId, chatJid) }.getOrDefault(false)
    fun setPushName(requestId: String, name: String): Boolean =
        isLoaded && requestId.isNotBlank() && name.isNotBlank() && runCatching { nativeSetPushName(requestId, name) }.getOrDefault(false)
    fun setAboutText(requestId: String, text: String): Boolean =
        isLoaded && requestId.isNotBlank() && runCatching { nativeSetAboutText(requestId, text) }.getOrDefault(false)
    fun reportSpam(requestId: String, chatJid: String, messageId: String, senderJid: String, timestampMillis: Long, flow: String): Boolean =
        isLoaded && requestId.isNotBlank() && chatJid.isNotBlank() && messageId.isNotBlank() &&
            runCatching { nativeReportSpam(requestId, chatJid, messageId, senderJid, timestampMillis, flow) }.getOrDefault(false)
    fun saveContact(requestId: String, jid: String, fullName: String, firstName: String): Boolean =
        isLoaded && requestId.isNotBlank() && jid.isNotBlank() &&
            runCatching { nativeSaveContact(requestId, jid, fullName, firstName) }.getOrDefault(false)
    fun groupInfo(requestId: String, groupJid: String): Boolean =
        isLoaded && requestId.isNotBlank() && groupJid.isNotBlank() && runCatching { nativeGroupInfo(requestId, groupJid) }.getOrDefault(false)
    fun groupList(requestId: String): Boolean =
        isLoaded && requestId.isNotBlank() && runCatching { nativeGroupList(requestId) }.getOrDefault(false)
    fun createGroup(requestId: String, subject: String, participantsText: String): Boolean =
        isLoaded && requestId.isNotBlank() && subject.isNotBlank() && participantsText.isNotBlank() &&
            runCatching { nativeCreateGroup(requestId, subject, participantsText) }.getOrDefault(false)
    fun groupAction(requestId: String, groupJid: String, action: String, payload: String): Boolean =
        isLoaded && requestId.isNotBlank() && groupJid.isNotBlank() && action.isNotBlank() &&
            runCatching { nativeGroupAction(requestId, groupJid, action, payload) }.getOrDefault(false)
    fun fetchPeerInfo(requestId: String, jid: String): Boolean =
        isLoaded && requestId.isNotBlank() && jid.isNotBlank() && runCatching { nativeFetchPeerInfo(requestId, jid) }.getOrDefault(false)
    fun subscribePresence(jid: String): Boolean =
        isLoaded && jid.isNotBlank() && runCatching { nativeSubscribePresence(jid) }.getOrDefault(false)
    fun sendChatState(chatJid: String, state: String): Boolean =
        isLoaded && chatJid.isNotBlank() && state.isNotBlank() && runCatching { nativeSendChatState(chatJid, state) }.getOrDefault(false)
    fun labelsView(requestId: String): Boolean =
        isLoaded && requestId.isNotBlank() && runCatching { nativeLabelsView(requestId) }.getOrDefault(false)
    fun labelAction(requestId: String, action: String, labelId: String, chatJid: String, name: String): Boolean =
        isLoaded && requestId.isNotBlank() && action.isNotBlank() &&
            runCatching { nativeLabelAction(requestId, action, labelId, chatJid, name) }.getOrDefault(false)
    fun starMessage(requestId: String, chatJid: String, messageId: String, fromMe: Boolean, senderJid: String, star: Boolean): Boolean =
        isLoaded && requestId.isNotBlank() && chatJid.isNotBlank() && messageId.isNotBlank() &&
            runCatching { nativeStarMessage(requestId, chatJid, messageId, fromMe, senderJid, star) }.getOrDefault(false)
    fun sendTextQuoted(chatJid: String, text: String, quotedId: String): String? =
        if (isLoaded) runCatching { nativeSendTextQuoted(chatJid, text, quotedId) }.getOrNull() else null
    fun fetchPrivacy(requestId: String): Boolean =
        isLoaded && requestId.isNotBlank() && runCatching { nativeFetchPrivacy(requestId) }.getOrDefault(false)
    fun setPrivacy(requestId: String, category: String, value: String): Boolean =
        isLoaded && requestId.isNotBlank() && category.isNotBlank() && value.isNotBlank() &&
            runCatching { nativeSetPrivacy(requestId, category, value) }.getOrDefault(false)
    fun setEphemeral(requestId: String, chatJid: String, seconds: Int): Boolean =
        isLoaded && requestId.isNotBlank() && chatJid.isNotBlank() && seconds >= 0 &&
            runCatching { nativeSetEphemeral(requestId, chatJid, seconds) }.getOrDefault(false)
    fun setDefaultEphemeral(requestId: String, seconds: Int): Boolean =
        isLoaded && requestId.isNotBlank() && seconds >= 0 &&
            runCatching { nativeSetDefaultEphemeral(requestId, seconds) }.getOrDefault(false)
    fun setLinkPreviews(requestId: String, disabled: Boolean): Boolean =
        isLoaded && requestId.isNotBlank() && runCatching { nativeSetLinkPreviews(requestId, disabled) }.getOrDefault(false)
    fun fetchAvatar(requestId: String, jid: String): Boolean =
        isLoaded && requestId.isNotBlank() && jid.isNotBlank() && runCatching { nativeFetchAvatar(requestId, jid) }.getOrDefault(false)
    fun markStatusViewed(requestId: String, messageId: String, senderJid: String): Boolean =
        isLoaded && requestId.isNotBlank() && messageId.isNotBlank() && senderJid.isNotBlank() &&
            runCatching { nativeMarkStatusViewed(requestId, messageId, senderJid) }.getOrDefault(false)
    fun sendStatusText(requestId: String, text: String, background: Long, recipientsText: String): Boolean =
        isLoaded && requestId.isNotBlank() && text.isNotBlank() && recipientsText.isNotBlank() &&
            runCatching { nativeSendStatusText(requestId, text, background, recipientsText) }.getOrDefault(false)
}
