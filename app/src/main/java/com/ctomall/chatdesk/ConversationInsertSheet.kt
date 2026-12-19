package com.ctomall.chatdesk

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun ConversationInsertSheet(emoji: Boolean, replies: List<String>, onInsert: (String) -> Unit, onDismiss: () -> Unit) {
    val c = dsColors
    ModalBottomSheet(onDismissRequest = onDismiss, containerColor = c.surfaceElev, contentColor = c.text,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).imePadding().padding(20.dp)) {
            Text(if (emoji) "表情" else "快速回复", fontSize = 22.sp)
            Spacer(Modifier.height(12.dp))
            if (emoji) {
                val choices = listOf("😀", "😂", "🥰", "😊", "👍", "🙏", "🎉", "❤️", "🔥", "✨", "😍", "🤝", "👏", "🌿", "☀️", "📦", "🛍️", "📍", "💬", "👌", "😉", "🤔", "😅", "🥳", "🌙", "🍃", "💫", "🫶")
                choices.chunked(7).forEach { row -> Row(Modifier.fillMaxWidth()) {
                    row.forEach { value -> TextButton({ onInsert(value) }, Modifier.weight(1f).heightIn(min = 44.dp), contentPadding = PaddingValues(0.dp)) { Text(value, fontSize = 24.sp) } }
                } }
            } else {
                Text("点选一条，内容会填入输入框，确认后再发送", color = c.text2, fontSize = 13.sp)
                if (replies.isEmpty()) Text("还没有快速回复，可在工具页添加。", modifier = Modifier.padding(vertical = 18.dp))
                replies.forEach { reply -> TextButton({ onInsert(reply) }, Modifier.fillMaxWidth()) { Text(reply) } }
            }
        }
    }
}
