package com.ctomall.chatdesk

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** Original ChatDesk composer shared by local notes and WhatsApp. Transport is supplied by the caller. */
@Composable
internal fun ChatComposer(
    draft: String,
    onDraftChange: (String) -> Unit,
    onSubmit: () -> Unit,
    onEmoji: () -> Unit,
    onAttach: () -> Unit,
    onQuickReply: () -> Unit,
    localOnly: Boolean,
    recording: Boolean = false
) {
    val c = dsColors
    val submitLabel = when {
        localOnly -> "保存本机记录"
        draft.isNotBlank() || recording -> "发送 WhatsApp 消息"
        else -> "录制语音"
    }
    Row(
        Modifier.fillMaxWidth().background(c.bg).padding(horizontal = 8.dp, vertical = 6.dp).padding(bottom = 2.dp),
        verticalAlignment = Alignment.Bottom
    ) {
        Row(
            Modifier.weight(1f).heightIn(min = 46.dp).clip(RoundedCornerShape(24.dp))
                .background(c.surface).border(1.dp, c.line, RoundedCornerShape(24.dp))
                .padding(3.dp),
            verticalAlignment = Alignment.Bottom
        ) {
            DsIconButton("smile", "表情", onEmoji, size = 38.dp, iconSize = 23.dp, tint = c.text2)
            Box(Modifier.weight(1f).heightIn(min = 36.dp, max = 112.dp).padding(vertical = 5.dp)) {
                if (draft.isEmpty()) Text(if (localOnly) "记一条本机文字…" else "输入消息…", color = c.text3, fontSize = 15.5.sp, modifier = Modifier.padding(top = 2.dp))
                BasicTextField(
                    value = draft, onValueChange = onDraftChange,
                    textStyle = TextStyle(color = c.text, fontSize = 15.5.sp, lineHeight = 21.sp),
                    cursorBrush = SolidColor(c.accentInk), maxLines = 4,
                    keyboardOptions = KeyboardOptions(imeAction = if (draft.contains('\n')) ImeAction.Default else ImeAction.Send),
                    keyboardActions = KeyboardActions(onSend = { if (draft.isNotBlank()) onSubmit() }),
                    modifier = Modifier.fillMaxWidth().semantics { contentDescription = if (localOnly) "本机记录输入框" else "WhatsApp 消息输入框" }
                )
            }
            DsIconButton("paperclip", "添加附件", onAttach, size = 38.dp, iconSize = 23.dp, tint = c.text2)
            DsIconButton("bolt", "插入常用语", onQuickReply, size = 38.dp, iconSize = 23.dp, tint = c.text2)
        }
        Spacer(Modifier.width(5.dp))
        Box(
            Modifier.size(46.dp).clip(CircleShape).background(c.fab)
                .pressClickable(scaleDown = 0.9f, onClick = onSubmit)
                .semantics { contentDescription = submitLabel },
            contentAlignment = Alignment.Center
        ) { AppIcon(if (draft.isNotBlank() || recording || localOnly) "send" else "mic", size = 23.dp, tint = c.fabInk) }
    }
}
