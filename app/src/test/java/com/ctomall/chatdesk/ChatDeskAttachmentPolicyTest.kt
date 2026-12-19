package com.ctomall.chatdesk

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ChatDeskAttachmentPolicyTest {
    @Test fun summariesDistinguishImageVideoDocumentAndKeepFileRoutingExplicit() {
        val image = ChatDeskPendingAttachment.Media("IMAGE", "/cache/image.jpg", "image.jpg", "image/jpeg", 204800, 0, "看看这个")
        assertEquals("图片：image.jpg · 200.0 KB\n说明：看看这个", ChatDeskAttachmentPolicy.mediaSummary(image))
        val video = ChatDeskPendingAttachment.Media("VIDEO", "/cache/clip.mp4", "clip.mp4", "video/mp4", 5 * 1024 * 1024, 12, "")
        assertEquals("视频：clip.mp4 · 5.0 MB · 12 秒", ChatDeskAttachmentPolicy.mediaSummary(video))
        // A video MIME sent through the explicit "文件" route stays labelled as a file, never upgraded to video.
        val file = ChatDeskPendingAttachment.Media("DOCUMENT", "/cache/clip.mp4", "clip.mp4", "video/mp4", 5 * 1024 * 1024, 0, "")
        assertEquals("文件：clip.mp4 · 5.0 MB\n说明：（无）", ChatDeskAttachmentPolicy.mediaSummary(file))
        val noSize = ChatDeskPendingAttachment.Media("DOCUMENT", "/cache/x.pdf", "x.pdf", "application/pdf", 0, 0, "说明文字")
        assertTrue(ChatDeskAttachmentPolicy.mediaSummary(noSize).contains("大小未知"))
    }

    @Test fun contactPreviewExplainsNameOnlyAndRejectsEmptyName() {
        val full = ChatDeskPendingAttachment.Contact("张三", "+8613800000000")
        assertEquals("名片：张三\n电话：+8613800000000", ChatDeskAttachmentPolicy.contactSummary(full))
        val nameOnly = ChatDeskPendingAttachment.Contact("李四", "")
        assertTrue(ChatDeskAttachmentPolicy.contactSummary(nameOnly).contains("只有姓名，没有电话号码"))
        val empty = ChatDeskPendingAttachment.Contact("  ", "+8613800000000")
        assertEquals("名片内容为空，不能发送", ChatDeskAttachmentPolicy.contactSummary(empty))
    }

    @Test fun locationPreviewMarksFreshStaleAndUnknownAndShowsAccuracy() {
        val now = 1_800_000_000_000L
        val fresh = ChatDeskPendingAttachment.Location(31.2304, 121.4737, now - 60_000L, 18.6)
        val freshText = ChatDeskAttachmentPolicy.locationSummary(fresh, now)
        assertTrue(freshText.contains("31.23040, 121.47370"))
        assertTrue(freshText.contains("定位时间："))
        assertTrue(freshText.contains("精度约 ±18 米"))
        assertTrue(!freshText.contains("上次已知位置"))
        val stale = ChatDeskPendingAttachment.Location(31.2304, 121.4737, now - 25 * 60_000L, null)
        val staleText = ChatDeskAttachmentPolicy.locationSummary(stale, now)
        assertTrue(staleText.contains("上次已知位置"))
        assertTrue(staleText.contains("约 25 分钟前"))
        assertTrue(staleText.contains("可能不是当前位置"))
        assertTrue(!staleText.contains("精度"))
        val unknown = ChatDeskPendingAttachment.Location(31.2304, 121.4737, 0L, 0.0)
        assertTrue(ChatDeskAttachmentPolicy.locationSummary(unknown, now).contains("定位时间未知"))
    }

    @Test fun sendingIsBlockedOfflineOrInvalidAndAllowedWhenReady() {
        val goodMedia = ChatDeskPendingAttachment.Media("IMAGE", "/cache/image.jpg", "image.jpg", "image/jpeg", 10, 0, "")
        val goodContact = ChatDeskPendingAttachment.Contact("张三", "")
        val goodLocation = ChatDeskPendingAttachment.Location(1.0, 2.0, 1000L, null)
        assertNull(ChatDeskAttachmentPolicy.blockReason(goodMedia, true))
        assertNull(ChatDeskAttachmentPolicy.blockReason(goodContact, true))
        assertNull(ChatDeskAttachmentPolicy.blockReason(goodLocation, true))
        assertTrue(ChatDeskAttachmentPolicy.blockReason(goodMedia, false)!!.contains("尚未连接"))
        assertTrue(ChatDeskAttachmentPolicy.blockReason(goodContact.copy(name = " "), true)!!.contains("姓名为空"))
        assertTrue(ChatDeskAttachmentPolicy.blockReason(goodMedia.copy(path = ""), true)!!.contains("文件不可用"))
        assertTrue(ChatDeskAttachmentPolicy.blockReason(ChatDeskPendingAttachment.Location(0.0, 0.0, 0L, null), true)!!.contains("没有有效坐标"))
    }
}
