package com.ctomall.chatdesk

import com.ctomall.chatdesk.bridge.BridgeEventListener
import com.ctomall.chatdesk.bridge.ChatDeskNativeBridge

/** Injectable connection/text boundary. Production uses the existing JNI; tests never log into a real account. */
internal sealed interface OutboundContent {
    data class Image(val path: String, val caption: String, val mime: String) : OutboundContent
    data class Video(val path: String, val caption: String, val mime: String, val seconds: Int) : OutboundContent
    data class Document(val path: String, val name: String, val mime: String, val caption: String) : OutboundContent
    data class Audio(val path: String, val mime: String, val seconds: Int) : OutboundContent
    data class Location(val latitude: Double, val longitude: Double, val name: String) : OutboundContent
    data class Contact(val name: String, val phone: String) : OutboundContent
    data class Poll(val question: String, val options: String, val selectable: Int) : OutboundContent
}

internal interface ChatBridgePort {
    val loaded: Boolean
    fun init(directory: String, listener: BridgeEventListener): Boolean
    fun connect()
    fun sendText(chatJid: String, text: String): String?
    fun send(chatJid: String, content: OutboundContent): String?
    fun mediaAvailable(chatJid: String, id: String): Boolean = false
    fun download(chatJid: String, id: String, kind: String, destination: String): Boolean = false
    fun chatAction(requestId: String, chatJid: String, action: String): Boolean = false
    fun blockContact(requestId: String, chatJid: String, block: Boolean): Boolean = false
    fun blockingState(requestId: String, chatJid: String): Boolean = false
    fun reportSpam(requestId: String, chatJid: String, messageId: String, senderJid: String, timestampMillis: Long, flow: String): Boolean = false
    fun saveContact(requestId: String, jid: String, fullName: String, firstName: String): Boolean = false
    fun votePoll(requestId: String, chatJid: String, messageId: String, optionsText: String): Boolean = false
    fun groupInfo(requestId: String, groupJid: String): Boolean = false
    fun groupList(requestId: String): Boolean = false
    fun createGroup(requestId: String, subject: String, participantsText: String): Boolean = false
    fun groupAction(requestId: String, groupJid: String, action: String, payload: String): Boolean = false
    fun fetchPeerInfo(requestId: String, jid: String): Boolean = false
    fun subscribePresence(jid: String): Boolean = false
    fun sendChatState(chatJid: String, state: String): Boolean = false
    fun labelsView(requestId: String): Boolean = false
    fun labelAction(requestId: String, action: String, labelId: String, chatJid: String, name: String): Boolean = false
    fun starMessage(requestId: String, chatJid: String, messageId: String, fromMe: Boolean, senderJid: String, star: Boolean): Boolean = false
    fun sendTextQuoted(chatJid: String, text: String, quotedId: String): String? = null
    fun fetchPrivacy(requestId: String): Boolean = false
    fun setPrivacy(requestId: String, category: String, value: String): Boolean = false
    fun setEphemeral(requestId: String, chatJid: String, seconds: Int): Boolean = false
    fun setDefaultEphemeral(requestId: String, seconds: Int): Boolean = false
    fun setLinkPreviews(requestId: String, disabled: Boolean): Boolean = false
    fun fetchAvatar(requestId: String, jid: String): Boolean = false
    fun markStatusViewed(requestId: String, messageId: String, senderJid: String): Boolean = false
    fun sendStatusReaction(senderJid: String, messageId: String, emoji: String): Boolean = false
    fun sendStatusText(requestId: String, text: String, background: Long, recipientsText: String): Boolean = false
}

internal object NativeChatBridgePort : ChatBridgePort {
    override val loaded get() = ChatDeskNativeBridge.isLoaded
    override fun init(directory: String, listener: BridgeEventListener) = ChatDeskNativeBridge.init(directory, listener)
    override fun connect() = ChatDeskNativeBridge.connect()
    override fun sendText(chatJid: String, text: String) = ChatDeskNativeBridge.sendTextMessage(chatJid, text)
    override fun mediaAvailable(chatJid: String, id: String) = ChatDeskNativeBridge.mediaAvailable(chatJid, id)
    override fun chatAction(requestId: String, chatJid: String, action: String) = ChatDeskNativeBridge.chatAction(requestId, chatJid, action)
    override fun blockContact(requestId: String, chatJid: String, block: Boolean) = ChatDeskNativeBridge.blockContact(requestId, chatJid, block)
    override fun blockingState(requestId: String, chatJid: String) = ChatDeskNativeBridge.blockingState(requestId, chatJid)
    override fun reportSpam(requestId: String, chatJid: String, messageId: String, senderJid: String, timestampMillis: Long, flow: String) =
        ChatDeskNativeBridge.reportSpam(requestId, chatJid, messageId, senderJid, timestampMillis, flow)
    override fun saveContact(requestId: String, jid: String, fullName: String, firstName: String) =
        ChatDeskNativeBridge.saveContact(requestId, jid, fullName, firstName)
    override fun votePoll(requestId: String, chatJid: String, messageId: String, optionsText: String) =
        ChatDeskNativeBridge.votePoll(requestId, chatJid, messageId, optionsText)
    override fun groupInfo(requestId: String, groupJid: String) = ChatDeskNativeBridge.groupInfo(requestId, groupJid)
    override fun groupList(requestId: String) = ChatDeskNativeBridge.groupList(requestId)
    override fun createGroup(requestId: String, subject: String, participantsText: String) = ChatDeskNativeBridge.createGroup(requestId, subject, participantsText)
    override fun groupAction(requestId: String, groupJid: String, action: String, payload: String) = ChatDeskNativeBridge.groupAction(requestId, groupJid, action, payload)
    override fun fetchPeerInfo(requestId: String, jid: String) = ChatDeskNativeBridge.fetchPeerInfo(requestId, jid)
    override fun subscribePresence(jid: String) = ChatDeskNativeBridge.subscribePresence(jid)
    override fun sendChatState(chatJid: String, state: String) = ChatDeskNativeBridge.sendChatState(chatJid, state)
    override fun labelsView(requestId: String) = ChatDeskNativeBridge.labelsView(requestId)
    override fun labelAction(requestId: String, action: String, labelId: String, chatJid: String, name: String) =
        ChatDeskNativeBridge.labelAction(requestId, action, labelId, chatJid, name)
    override fun starMessage(requestId: String, chatJid: String, messageId: String, fromMe: Boolean, senderJid: String, star: Boolean) =
        ChatDeskNativeBridge.starMessage(requestId, chatJid, messageId, fromMe, senderJid, star)
    override fun sendTextQuoted(chatJid: String, text: String, quotedId: String) =
        ChatDeskNativeBridge.sendTextQuoted(chatJid, text, quotedId)
    override fun fetchPrivacy(requestId: String) = ChatDeskNativeBridge.fetchPrivacy(requestId)
    override fun setPrivacy(requestId: String, category: String, value: String) =
        ChatDeskNativeBridge.setPrivacy(requestId, category, value)
    override fun setEphemeral(requestId: String, chatJid: String, seconds: Int) =
        ChatDeskNativeBridge.setEphemeral(requestId, chatJid, seconds)
    override fun setDefaultEphemeral(requestId: String, seconds: Int) =
        ChatDeskNativeBridge.setDefaultEphemeral(requestId, seconds)
    override fun setLinkPreviews(requestId: String, disabled: Boolean) =
        ChatDeskNativeBridge.setLinkPreviews(requestId, disabled)
    override fun fetchAvatar(requestId: String, jid: String) = ChatDeskNativeBridge.fetchAvatar(requestId, jid)
    override fun markStatusViewed(requestId: String, messageId: String, senderJid: String) =
        ChatDeskNativeBridge.markStatusViewed(requestId, messageId, senderJid)
    override fun sendStatusReaction(senderJid: String, messageId: String, emoji: String) =
        ChatDeskNativeBridge.sendReaction("status@broadcast", messageId, false, senderJid, emoji)
    override fun sendStatusText(requestId: String, text: String, background: Long, recipientsText: String) =
        ChatDeskNativeBridge.sendStatusText(requestId, text, background, recipientsText)
    override fun download(chatJid: String, id: String, kind: String, destination: String): Boolean = when (kind) {
        "IMAGE" -> ChatDeskNativeBridge.downloadImage(chatJid, id, destination)
        "VIDEO" -> ChatDeskNativeBridge.downloadVideo(chatJid, id, destination)
        "AUDIO" -> ChatDeskNativeBridge.downloadAudio(chatJid, id, destination)
        "STICKER" -> ChatDeskNativeBridge.downloadSticker(chatJid, id, destination)
        "DOCUMENT" -> ChatDeskNativeBridge.downloadDocument(chatJid, id, destination)
        else -> false
    }
    override fun send(chatJid: String, content: OutboundContent): String? = when (content) {
        is OutboundContent.Image -> ChatDeskNativeBridge.sendImage(chatJid, content.path, content.caption, content.mime)
        is OutboundContent.Video -> ChatDeskNativeBridge.sendVideo(chatJid, content.path, content.caption, content.mime, content.seconds)
        is OutboundContent.Document -> ChatDeskNativeBridge.sendDocument(chatJid, content.path, content.name, content.mime, content.caption)
        is OutboundContent.Audio -> ChatDeskNativeBridge.sendAudio(chatJid, content.path, content.mime, content.seconds)
        is OutboundContent.Location -> ChatDeskNativeBridge.sendLocation(chatJid, content.latitude, content.longitude, content.name)
        is OutboundContent.Contact -> ChatDeskNativeBridge.sendContact(chatJid, content.name, content.phone)
        is OutboundContent.Poll -> ChatDeskNativeBridge.sendPoll(chatJid, content.question, content.options, content.selectable)
    }
}
