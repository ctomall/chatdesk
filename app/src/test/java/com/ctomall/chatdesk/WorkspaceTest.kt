package com.ctomall.chatdesk

import android.content.Context
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.test.core.app.ApplicationProvider
import org.junit.*
import org.junit.Assert.*
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk=[34],qualifiers="w320dp-h640dp-xhdpi")
class WorkspaceTest {
    @get:Rule val compose=createComposeRule()
    private val context get()=ApplicationProvider.getApplicationContext<Context>()
    @Test fun cleanInstallAndEdit() {
        val store=ChatDeskStore(context)
        assertTrue(store.entries.isEmpty() && store.archive.isEmpty())
        val controller=UpdateController(context)
        compose.setContent {ChatDeskApp(store,controller) {}}
        compose.onNodeWithText("新建草稿").performClick()
        compose.onNode(hasSetTextAction()).performTextInput("hello")
        compose.onNodeWithText("保存").performClick()
        compose.waitForIdle()
        val next=ChatDeskStore(context)
        assertEquals("hello",next.entries.single().body)
        next.save("草稿","changed",next.entries.single().id)
        assertEquals("changed",ChatDeskStore(context).entries.single().body)
        next.remove(next.entries.single().id)
        assertTrue(ChatDeskStore(context).entries.isEmpty())
    }
    @Test fun archiveFiltersStockAndPreservesOriginal() {
        val raw="""{"messages":{"a":[{"id":"m-self-1","from":"me","text":"stock"},{"id":"m-12345678-a","from":"me","text":"user"}]},"settings":{"theme":"dark","quickReplies":["好的，收到！","custom"]},"statuses":[{"id":"status-12345678-b","caption":"saved"}]}"""
        val old=context.getSharedPreferences("chatdesk_state",0)
        old.edit().putString("state_v1",raw).commit()
        val store=ChatDeskStore(context)
        assertEquals("dark",store.theme)
        assertEquals(listOf("user","saved","custom"),store.archive)
        assertTrue(store.entries.isEmpty())
        assertEquals(raw,old.getString("state_v1",null))
    }
    @Test fun upgradesMonotonically(){
        assertTrue(BuildConfig.VERSION_CODE>2000003)
        assertEquals(BuildConfig.VERSION_CODE.toLong(),UpdateController.parseVersionCode(BuildConfig.VERSION_NAME))
        val u=UpdateController(context)
        u.downloadUpdate()
        assertEquals("error",u.state.state)
    }
}
