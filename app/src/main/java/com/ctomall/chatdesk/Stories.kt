package com.ctomall.chatdesk

import android.content.Intent
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import org.json.JSONObject
import java.text.DateFormat
import java.util.Date

private val storyColors = linkedMapOf(
    "teal" to "青绿", "sunset" to "晚霞", "forest" to "森林", "ocean" to "海洋",
    "lilac" to "丁香", "sand" to "沙丘", "night" to "夜色"
)

private data class StoryItem(val id: String, val text: String, val bg: String, val date: String)

private fun Modifier.storyBackground(bg: String) =
    background(Brush.linearGradient(storyGradient(bg))).background(Color.Black.copy(alpha = .28f))

@Composable
fun Stories(store: ChatDeskStore) {
    val context = LocalContext.current
    val c = dsColors
    val stories = remember(store.entries) {
        val dates = DateFormat.getDateTimeInstance(DateFormat.SHORT, DateFormat.SHORT)
        store.entries.filter { it.kind == "story" }.map { entry ->
            val data = runCatching { JSONObject(entry.body) }.getOrNull()
            StoryItem(entry.id, data?.optString("text", entry.body) ?: entry.body,
                data?.optString("bg") ?: "teal", dates.format(Date(entry.time)))
        }
    }
    var viewing by rememberSaveable { mutableStateOf<String?>(null) }
    var editing by rememberSaveable { mutableStateOf(false) }
    val index = stories.indexOfFirst { it.id == viewing }
    val current = stories.getOrNull(index)

    Column(Modifier.fillMaxSize()) {
        DsTopBar("更新", large = true) {
            if (stories.isNotEmpty()) DsIconButton("pencil", "写近况", { editing = true },
                background = c.accentSoft, tint = c.accentInk)
        }
        Row(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically) {
            Text("我的近况", Modifier.weight(1f), color = c.text, fontSize = 19.sp, fontWeight = FontWeight.Bold)
            DsChip("仅本机 · ${stories.size} 条")
        }
        if (stories.isEmpty()) {
            Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()),
                horizontalAlignment = Alignment.CenterHorizontally) {
                DsEmptyState("status", "还没有近况", "写下此刻的想法，选个背景色。\n保存后只有你能看到，也可以主动分享文字。")
                DsButton("写近况", { editing = true }, kind = ButtonKind.Accent, icon = "pencil")
            }
        } else {
            LazyVerticalGrid(GridCells.Adaptive(144.dp), contentPadding = PaddingValues(16.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                items(stories, key = { it.id }) { story ->
                    Column(Modifier.aspectRatio(.78f).clip(RoundedCornerShape(20.dp))
                        .storyBackground(story.bg).pressClickable { viewing = story.id }.padding(14.dp),
                        horizontalAlignment = Alignment.CenterHorizontally) {
                        Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
                            Text(story.text, color = Color.White, fontSize = 18.sp, lineHeight = 25.sp,
                                fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center,
                                maxLines = 5, overflow = TextOverflow.Ellipsis)
                        }
                        Text(story.date, color = Color.White, fontSize = 11.sp, maxLines = 1)
                    }
                }
            }
        }
    }

    if (editing) {
        StoryEditor(current, onClose = { editing = false }) { text, bg ->
            val body = JSONObject().put("text", text.trim()).put("bg", bg).toString()
            store.save("story", body, current?.id)
            editing = false
            store.showToast("近况已保存到本机")
        }
    } else if (current != null) {
        var deleting by remember(current.id) { mutableStateOf(false) }
        Dialog({ viewing = null }, properties = DialogProperties(usePlatformDefaultWidth = false)) {
            Column(Modifier.fillMaxSize().storyBackground(current.bg).safeDrawingPadding().padding(12.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    DsIconButton("close", "关闭近况", { viewing = null }, tint = Color.White)
                    Text("我的近况", Modifier.weight(1f), color = Color.White, fontWeight = FontWeight.Bold)
                    DsIconButton("pencil", "编辑近况", { editing = true }, tint = Color.White)
                    DsIconButton("delete", "删除近况", { deleting = true }, tint = Color.White)
                }
                key(current.id) {
                    Box(Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState())
                        .padding(20.dp), contentAlignment = Alignment.Center) {
                        Text(current.text, color = Color.White, textAlign = TextAlign.Center,
                            fontSize = if (current.text.length > 80) 22.sp else 30.sp, lineHeight = 40.sp)
                    }
                }
                Text(current.date, Modifier.align(Alignment.CenterHorizontally), color = Color.White, fontSize = 13.sp)
                DsButton("分享文字", {
                    val send = Intent(Intent.ACTION_SEND).apply {
                        type = "text/plain"
                        putExtra(Intent.EXTRA_TEXT, current.text)
                    }
                    runCatching { context.startActivity(Intent.createChooser(send, "分享近况")) }
                        .onFailure { store.showToast("无法打开分享面板") }
                }, Modifier.align(Alignment.CenterHorizontally).padding(vertical = 16.dp), icon = "share")
                if (stories.size > 1) Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically) {
                    DsTextButton("上一条", { viewing = stories[(index + stories.size - 1) % stories.size].id }, color = Color.White)
                    Text("${index + 1} / ${stories.size}", color = Color.White)
                    DsTextButton("下一条", { viewing = stories[(index + 1) % stories.size].id }, color = Color.White)
                }
            }
            if (deleting) AlertDialog(onDismissRequest = { deleting = false },
                title = { Text("删除这条近况？") }, text = { Text("从本机删除后无法恢复。") },
                dismissButton = { DsTextButton("取消", { deleting = false }) },
                confirmButton = { DsTextButton("删除", {
                    viewing = (stories.getOrNull(index + 1) ?: stories.getOrNull(index - 1))?.id
                    store.remove(current.id)
                }, color = c.danger) })
        }
    }
}

@Composable
private fun StoryEditor(item: StoryItem?, onClose: () -> Unit, onSave: (String, String) -> Unit) {
    var text by rememberSaveable(item?.id) { mutableStateOf(item?.text.orEmpty()) }
    var bg by rememberSaveable(item?.id) { mutableStateOf(item?.bg ?: "teal") }
    val focus = remember { FocusRequester() }
    Dialog(onClose, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Column(Modifier.fillMaxSize().storyBackground(bg).safeDrawingPadding().imePadding().padding(12.dp),
            horizontalAlignment = Alignment.CenterHorizontally) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                DsIconButton("close", "取消编辑", onClose, tint = Color.White)
                Text(if (item == null) "写近况" else "编辑近况", Modifier.weight(1f), color = Color.White,
                    fontWeight = FontWeight.Bold)
                DsButton("保存到本机", { onSave(text, bg) }, enabled = text.isNotBlank(), small = true)
            }
            Box(Modifier.weight(1f).fillMaxWidth().padding(horizontal = 16.dp), contentAlignment = Alignment.Center) {
                val style = TextStyle(color = Color.White, fontSize = if (text.length > 80) 22.sp else 30.sp,
                    lineHeight = 40.sp, textAlign = TextAlign.Center)
                BasicTextField(text, { text = it }, modifier = Modifier.fillMaxWidth().focusRequester(focus),
                    textStyle = style, cursorBrush = SolidColor(Color.White), decorationBox = { input ->
                        Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                            if (text.isEmpty()) Text("写下此刻的想法…", style = style, color = Color.White.copy(alpha = .75f))
                            input()
                        }
                    })
                LaunchedEffect(Unit) { focus.requestFocus() }
            }
            Row(Modifier.horizontalScroll(rememberScrollState()).padding(vertical = 8.dp)) {
                storyColors.forEach { (value, label) ->
                    Box(Modifier.size(48.dp).clip(CircleShape).pressClickable { bg = value }
                        .semantics { contentDescription = "${label}背景"; selected = bg == value }
                        .padding(5.dp).border(if (bg == value) 3.dp else 1.dp, Color.White, CircleShape)
                        .background(Brush.linearGradient(storyGradient(value)), CircleShape),
                        contentAlignment = Alignment.Center) {
                        if (bg == value) AppIcon("check", tint = Color.White)
                    }
                }
            }
        }
    }
}
