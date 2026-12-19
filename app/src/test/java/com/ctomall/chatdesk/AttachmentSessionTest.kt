package com.ctomall.chatdesk

import java.nio.file.Files
import java.io.File
import org.junit.Assert.*
import org.junit.Test

class AttachmentSessionTest {
    @Test fun resultIsRejectedAfterAccountChatChangeOrLeavingScreen() {
        val owner = AttachmentSession("account-a", "chat-a")
        assertTrue(owner.accepts("account-a", "chat-a"))
        assertFalse(owner.accepts("account-b", "chat-a"))
        assertFalse(owner.accepts("account-a", "chat-b"))
        owner.close()
        assertFalse(owner.accepts("account-a", "chat-a"))
    }

    @Test fun cancellationDeletesOnlyOurDirectStagedCopyNotUserFileOrTraversal() {
        val root = Files.createTempDirectory("chatdesk-stage-test").toFile()
        try {
            val staged = File(root, "chatdesk_out").apply { mkdirs() }
            val copy = File(staged, "copy.jpg").apply { writeText("copied") }
            val original = File(root, "original.jpg").apply { writeText("user original") }
            assertFalse(discardStagedAttachment(root, original.path))
            assertFalse(discardStagedAttachment(root, File(staged, "../original.jpg").path))
            assertTrue(original.exists())
            assertTrue(discardStagedAttachment(root, copy.path))
            assertFalse(copy.exists())
            assertFalse(discardStagedAttachment(root, copy.path))
        } finally { root.deleteRecursively() }
    }
}
