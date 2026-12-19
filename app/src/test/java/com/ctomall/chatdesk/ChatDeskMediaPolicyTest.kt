package com.ctomall.chatdesk

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ChatDeskMediaPolicyTest {
    private fun line(
        type: String, id: String = "m1", fromMe: Boolean = false, mediaPath: String = "",
        fileSize: Long = 0L, deleted: Boolean = false
    ) = ChatDeskLine(
        id = id, chatJid = "123@s.whatsapp.net", senderJid = "123@s.whatsapp.net", senderName = "Alice",
        fromMe = fromMe, timestamp = 1000L, text = "", status = "RECEIVED", msgType = type,
        mediaPath = mediaPath, fileName = "report.pdf", fileSize = fileSize, deleted = deleted
    )

    @Test fun availableMediaShowsOneDownloadActionWithSizeAndReadyFileIsPreview() {
        val image = line("IMAGE", fileSize = 204800L)
        val ui = ChatDeskMediaPolicy.presentation(image, "123@s.whatsapp.net", false, true, null)!!
        assertEquals(BridgeMediaState.DOWNLOADABLE, ui.state)
        assertEquals("下载", ui.actionLabel)
        assertEquals("200.0 KB", ui.sizeLabel)
        // The same line becomes READY once its local file is present.
        assertEquals(BridgeMediaState.READY, ChatDeskMediaPolicy.presentation(image, "123@s.whatsapp.net", true, true, null)!!.state)
        // Unknown availability is explicitly CHECKING, never a fabricated ready/downloading state.
        assertEquals(BridgeMediaState.CHECKING, ChatDeskMediaPolicy.presentation(image, "123@s.whatsapp.net", false, null, null)!!.state)
        // Explicitly unavailable summary has no download/retry button.
        val unavailable = ChatDeskMediaPolicy.presentation(image, "123@s.whatsapp.net", false, false, null)!!
        assertEquals(BridgeMediaState.UNAVAILABLE, unavailable.state)
        assertEquals("", unavailable.actionLabel)
        assertTrue(unavailable.message.contains("当前没有下载资料"))
    }

    @Test fun downloadingAndFailureStatesDistinguishRetryFromUnavailable() {
        val audio = line("AUDIO")
        val downloading = ChatDeskMediaPolicy.presentation(audio, "123@s.whatsapp.net", false, true, BridgeMediaTask("DOWNLOADING"))!!
        assertEquals(BridgeMediaState.DOWNLOADING, downloading.state)
        assertEquals("", downloading.actionLabel)
        val failed = ChatDeskMediaPolicy.presentation(audio, "123@s.whatsapp.net", false, true, BridgeMediaTask("FAILED", "语音下载失败，请稍后重试"))!!
        assertEquals(BridgeMediaState.FAILED, failed.state)
        assertEquals("重试", failed.actionLabel)
        assertEquals("语音下载失败，请稍后重试", failed.message)
        val gone = ChatDeskMediaPolicy.presentation(audio, "123@s.whatsapp.net", false, true, BridgeMediaTask("FAILED", "当前没有下载资料，可请对方重发", unavailable = true))!!
        assertEquals(BridgeMediaState.UNAVAILABLE, gone.state)
        assertEquals("", gone.actionLabel)
    }

    @Test fun missingLocalFileOffersRedownloadAndDocumentUsesFileLanguage() {
        val doc = line("DOCUMENT", mediaPath = "/deleted/report.pdf")
        val redo = ChatDeskMediaPolicy.presentation(doc, "123@s.whatsapp.net", false, null, null)!!
        assertEquals(BridgeMediaState.FAILED, redo.state)
        assertEquals("重新下载", redo.actionLabel)
        assertTrue(redo.message.contains("本地文件已失效"))
        val gone = ChatDeskMediaPolicy.presentation(doc, "123@s.whatsapp.net", false, false, null)!!
        assertEquals(BridgeMediaState.UNAVAILABLE, gone.state)
        assertTrue(gone.message.contains("文件已失效"))
        assertEquals("文件已失效或当前没有下载资料，可请对方重发", ChatDeskMediaPolicy.unavailableMessage("DOCUMENT"))
    }

    @Test fun allFiveReceivedMediaTypesAreSupportedButOwnOrDeletedOrTextAreNotGivenDownloadButtons() {
        for (type in listOf("IMAGE", "AUDIO", "DOCUMENT", "VIDEO", "STICKER")) {
            val ui = ChatDeskMediaPolicy.presentation(line(type, fileSize = 4096L), "123@s.whatsapp.net", false, true, null)
            assertEquals(BridgeMediaState.DOWNLOADABLE, ui!!.state)
        }
        assertNull(ChatDeskMediaPolicy.presentation(line("IMAGE", fromMe = true), "123@s.whatsapp.net", false, true, null))
        assertEquals(BridgeMediaState.READY, ChatDeskMediaPolicy.presentation(line("VIDEO", fromMe = true, mediaPath = "/out/v.mp4"), "123@s.whatsapp.net", true, null, null)!!.state)
        assertNull(ChatDeskMediaPolicy.presentation(line("TEXT"), "123@s.whatsapp.net", false, true, null))
        assertNull(ChatDeskMediaPolicy.presentation(line("IMAGE", deleted = true), "123@s.whatsapp.net", false, true, null))
        assertEquals("123@s.whatsapp.net\u001fm1", ChatDeskMediaPolicy.key("123@s.whatsapp.net", "m1"))
    }
}
