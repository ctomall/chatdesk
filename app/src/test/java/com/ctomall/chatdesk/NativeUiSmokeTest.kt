package com.ctomall.chatdesk

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.view.View
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.platform.LocalView
import androidx.test.core.app.ApplicationProvider
import org.junit.Rule
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import java.io.FileOutputStream

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w390dp-h844dp-xxhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class NativeUiSmokeTest {
    @get:Rule
    val compose = createComposeRule()

    @Test
    fun homeRendersAndOpensChat() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val store = ChatDeskStore(context)
        val update = UpdateController(context)
        update.hasChecked = true
        compose.setContent {
            ChatDeskApp(store = store, updateController = update, onExit = {})
        }
        compose.waitForIdle()
        compose.onNodeWithText("ChatDesk").assertExists()
        compose.onNodeWithText("最近更新").assertDoesNotExist()
        compose.onNodeWithText("Nora Lin").performClick()
        compose.waitForIdle()
        compose.onNodeWithText("周末的行程定了吗？").assertExists()
        compose.onNodeWithText("Nora Lin").assertExists()
    }

    @Test
    fun sendingFromComposerAddsMessage() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val store = ChatDeskStore(context)
        val update = UpdateController(context)
        update.hasChecked = true
        compose.setContent {
            ChatDeskApp(store = store, updateController = update, onExit = {})
        }
        compose.waitForIdle()
        compose.onNodeWithText("Nora Lin").performClick()
        compose.waitForIdle()
        compose.runOnIdle { store.setDraft("nora", "原生发送测试") }
        compose.waitForIdle()
        compose.onNodeWithContentDescription("发送消息").performClick()
        compose.waitForIdle()
        compose.onNodeWithText("原生发送测试").assertExists()
        compose.runOnIdle {
            assertEquals("原生发送测试", store.messages("nora").last().text)
            assertEquals("me", store.messages("nora").last().from)
            assertEquals("", store.draft("nora"))
        }
    }

    @Test
    fun sheetsMenusAndDialogsRender() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val store = ChatDeskStore(context)
        val update = UpdateController(context)
        update.hasChecked = true
        compose.setContent {
            ChatDeskApp(store = store, updateController = update, onExit = {})
        }
        compose.waitForIdle()
        compose.runOnIdle { store.openMenu(MenuKind.ChatList) }
        compose.waitForIdle()
        compose.onNodeWithText("全部标为已读").assertExists()
        compose.runOnIdle { store.openSheet(SheetKind.NewChat) }
        compose.waitForIdle()
        compose.onNodeWithText("新建群组").assertExists()
        compose.runOnIdle { store.openSheet(SheetKind.Dialer) }
        compose.waitForIdle()
        compose.onNodeWithText("数字键盘").assertExists()
        compose.runOnIdle { store.openDialog(DialogKind.Risk) }
        compose.waitForIdle()
        compose.onNodeWithText("这是一条高风险的可疑消息").assertExists()
        compose.runOnIdle { store.dismissTransientOverlays() }
        compose.waitForIdle()
        compose.onNodeWithText("这是一条高风险的可疑消息").assertDoesNotExist()
    }

    @Test
    fun allSheetsOpenWithoutCrashing() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val store = ChatDeskStore(context)
        val update = UpdateController(context)
        update.hasChecked = true
        compose.setContent {
            ChatDeskApp(store = store, updateController = update, onExit = {})
        }
        compose.waitForIdle()
        val sheets = listOf(
            SheetKind.NewChat to "新建会话",
            SheetKind.CallPicker to "发起新通话",
            SheetKind.Attach to "添加附件",
            SheetKind.QuickReplies to "快速回复",
            SheetKind.PhotoPicker to "选择照片",
            SheetKind.Emoji to "表情",
            SheetKind.Dialer to "数字键盘",
            SheetKind.Schedule to "安排通话",
            SheetKind.Favorites to "特别关注",
            SheetKind.StatusComposer to "发布近况",
            SheetKind.Profile to "个人资料",
            SheetKind.Qr to "二维码"
        )
        sheets.forEach { (kind, expectedTitle) ->
            compose.runOnIdle { store.openSheet(kind, "nora") }
            compose.waitForIdle()
            compose.onAllNodesWithText(expectedTitle)[0].assertExists()
            compose.runOnIdle { store.dismissTransientOverlays() }
            compose.waitForIdle()
        }
    }

    @Test
    fun captureCoreScreens() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val store = ChatDeskStore(context)
        val update = UpdateController(context)
        update.hasChecked = true
        var root: View? = null
        compose.setContent {
            ChatDeskApp(store = store, updateController = update, onExit = {})
            val view = LocalView.current
            SideEffect { root = view }
        }
        compose.waitForIdle()
        capture(root!!, "01-chats")
        compose.runOnIdle { store.switchTab(TabId.Calls) }
        compose.waitForIdle()
        capture(root, "02-calls")
        compose.runOnIdle { store.switchTab(TabId.Updates) }
        compose.waitForIdle()
        capture(root, "03-updates")
        compose.runOnIdle { store.switchTab(TabId.Tools) }
        compose.waitForIdle()
        capture(root, "04-tools")
        compose.runOnIdle { store.switchTab(TabId.Chats); store.openChat("nora") }
        compose.waitForIdle()
        capture(root, "05-chat-nora")
        compose.runOnIdle { store.goBack(); store.openChat("kitchen") }
        compose.waitForIdle()
        capture(root, "06-chat-risk")
        compose.runOnIdle { store.goBack(); store.navigate(Screen.Settings) }
        compose.waitForIdle()
        capture(root, "07-settings")
        compose.runOnIdle { store.navigate(Screen.SettingsDetail("chats")) }
        compose.waitForIdle()
        capture(root, "08-theme-settings")
        compose.runOnIdle {
            store.updateSettings { it.copy(theme = "dark") }
            store.goBack()
        }
        compose.waitForIdle()
        capture(root, "09-settings-dark")
        compose.runOnIdle {
            store.updateSettings { it.copy(theme = "light") }
            store.navigate(Screen.About)
        }
        compose.waitForIdle()
        capture(root, "10-about")
    }

    @Test
    fun switchTapAndSearchInputWork() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val store = ChatDeskStore(context)
        val update = UpdateController(context)
        update.hasChecked = true
        compose.setContent {
            ChatDeskApp(store = store, updateController = update, onExit = {})
        }
        compose.waitForIdle()
        compose.runOnIdle { store.navigate(Screen.SettingsDetail("privacy")) }
        compose.waitForIdle()
        compose.onNodeWithContentDescription("已读回执").performClick()
        compose.waitForIdle()
        compose.runOnIdle { assertEquals(false, store.data.settings.readReceipts) }

        compose.runOnIdle { store.switchTab(TabId.Chats) }
        compose.waitForIdle()
        compose.onNode(hasSetTextAction()).performClick()
        compose.onNode(hasSetTextAction()).performTextInput("Nora")
        compose.waitForIdle()
        compose.runOnIdle { assertEquals("Nora", store.chatSearch) }
        compose.onNodeWithText("Nora Lin").assertExists()
    }

    private fun capture(view: View, name: String) {
        val bitmap = Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888)
        view.draw(Canvas(bitmap))
        val dir = File("build/native-screenshots").apply { mkdirs() }
        FileOutputStream(File(dir, "$name.png")).use { out ->
            bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)
        }
    }
}
