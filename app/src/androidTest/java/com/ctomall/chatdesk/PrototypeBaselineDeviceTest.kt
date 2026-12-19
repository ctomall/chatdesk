package com.ctomall.chatdesk

import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.uiautomator.By
import androidx.test.uiautomator.UiDevice
import androidx.test.uiautomator.Until
import org.junit.Assert.*
import org.junit.Test
import java.io.File

/** Reads the independently installed published prototype. No reset, code injection or prototype data mutation. */
class PrototypeBaselineDeviceTest {
    @Test fun capturePublishedPrototypePagesWithObservedControls() {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val device = UiDevice.getInstance(instrumentation)
        val output = File(instrumentation.targetContext.getExternalFilesDir(null), "v102-baseline-pages").apply { mkdirs() }
        device.executeShellCommand("am force-stop com.ctomall.chatdesk.prototype")
        device.executeShellCommand("am start -n com.ctomall.chatdesk.prototype/.MainActivity")
        assertTrue(device.wait(Until.hasObject(By.pkg("com.ctomall.chatdesk.prototype")), 10000))
        val nora = device.wait(Until.findObject(By.textStartsWith("Nora Lin")), 10000)
        assertNotNull("Original chat list must expose the published Nora fixture", nora)
        device.waitForIdle()
        device.takeScreenshot(File(output, "01-home.png"))
        device.dumpWindowHierarchy(File(output, "01-home.xml"))
        nora.click()
        val attach = device.wait(Until.findObject(By.text("添加附件")), 10000)
        assertNotNull("Original conversation composer must be mounted", attach)
        device.waitForIdle()
        device.takeScreenshot(File(output, "02-chat.png"))
        device.dumpWindowHierarchy(File(output, "02-chat.xml"))
        attach.click()
        // Some emulator WebView builds expose the original CSS-animated sheet below the viewport.
        // Record its actual state rather than silently treating an off-screen sheet as visually verified.
        val quickReplyVisible = device.wait(Until.hasObject(By.text("快速回复")), 5000)
        File(output, "attachment-visibility.txt").writeText("quickReplyVisible=$quickReplyVisible; inspect hierarchy bounds before visual acceptance")
        device.waitForIdle()
        device.takeScreenshot(File(output, "03-attachments.png"))
        device.dumpWindowHierarchy(File(output, "03-attachments.xml"))
        device.pressBack()
        val peer = device.wait(Until.findObject(By.textStartsWith("Nora Lin")), 5000)
        assertNotNull(peer)
        peer.click()
        assertNotNull(device.wait(Until.findObject(By.text("分享")), 5000))
        device.waitForIdle()
        device.takeScreenshot(File(output, "04-peer.png"))
        device.dumpWindowHierarchy(File(output, "04-peer.xml"))
        device.pressBack()
        device.pressBack()
        val tools = device.wait(Until.findObject(By.text("工具")), 5000)
        assertNotNull(tools)
        tools.click()
        assertNotNull(device.wait(Until.findObject(By.text("拓展你的业务")), 5000))
        device.waitForIdle()
        device.takeScreenshot(File(output, "05-tools.png"))
        device.dumpWindowHierarchy(File(output, "05-tools.xml"))
    }
}
