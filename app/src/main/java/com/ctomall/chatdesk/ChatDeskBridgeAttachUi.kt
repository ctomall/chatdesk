package com.ctomall.chatdesk

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

sealed interface BridgeAttachAction {
    data object Image : BridgeAttachAction
    data object Video : BridgeAttachAction
    data object File : BridgeAttachAction
    data object Location : BridgeAttachAction
    data object Contact : BridgeAttachAction
    data object Poll : BridgeAttachAction
}

/**
 * v4.32 unified attachment sheet inside the WhatsApp chat. Uses the same ModalBottomSheet, field colors, rounded
 * tiles, icons and type as the existing sheets. Six labelled targets replace the old split between image button,
 * MIME-detecting paperclip and top-right session-options menu.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BridgeAttachmentPanel(
    recipientName: String,
    onDismiss: () -> Unit,
    onAction: (BridgeAttachAction) -> Unit
) {
    val c = dsColors
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = c.surfaceElev,
        contentColor = c.text,
        shape = RoundedCornerShape(topStart = 27.dp, topEnd = 27.dp),
        tonalElevation = 0.dp,
        scrimColor = Color.Black.copy(alpha = if (c.isDark) .62f else .30f),
        dragHandle = {
            Box(Modifier.padding(top = 10.dp, bottom = 7.dp).width(38.dp).height(4.dp).clip(RoundedCornerShape(2.dp)).background(c.lineStrong))
        }
    ) {
        Column(
            Modifier.fillMaxWidth().imePadding().navigationBarsPadding().padding(horizontal = 20.dp).padding(bottom = 22.dp)
        ) {
            Text("发送内容", color = c.text, fontSize = 22.sp, fontWeight = FontWeight.Bold, letterSpacing = (-0.5).sp, modifier = Modifier.padding(bottom = 3.dp))
            Text("发送到：$recipientName（WhatsApp）", color = c.text2, fontSize = 13.sp, lineHeight = 19.sp)
            Text("选择要发送的内容。取消、拒绝权限或返回都不会发送。", color = c.text3, fontSize = 12.sp, lineHeight = 17.sp, modifier = Modifier.padding(top = 2.dp, bottom = 12.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                BridgeAttachTile("图片", "image", Modifier.weight(1f)) { onAction(BridgeAttachAction.Image) }
                BridgeAttachTile("视频", "video", Modifier.weight(1f)) { onAction(BridgeAttachAction.Video) }
                BridgeAttachTile("文件", "doc", Modifier.weight(1f)) { onAction(BridgeAttachAction.File) }
            }
            Spacer(Modifier.height(10.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                BridgeAttachTile("位置", "pin", Modifier.weight(1f)) { onAction(BridgeAttachAction.Location) }
                BridgeAttachTile("联系人", "person", Modifier.weight(1f)) { onAction(BridgeAttachAction.Contact) }
                BridgeAttachTile("投票", "poll", Modifier.weight(1f)) { onAction(BridgeAttachAction.Poll) }
            }
            Text("视频和文件分开选择：选“文件”时按文件发送，不会自动改成视频。", color = c.text3, fontSize = 11.5.sp, lineHeight = 16.sp, modifier = Modifier.padding(top = 11.dp))
        }
    }
}

@Composable
private fun BridgeAttachTile(label: String, icon: String, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val c = dsColors
    Column(
        modifier.height(82.dp).clip(RoundedCornerShape(16.dp)).background(c.field)
            .pressClickable(scaleDown = 0.97f, onClick = onClick)
            .semantics(mergeDescendants = true) { role = Role.Button }
            .padding(horizontal = 6.dp, vertical = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Box(Modifier.size(34.dp).clip(CircleShape).background(c.accentSoft), contentAlignment = Alignment.Center) {
            AppIcon(icon, size = 19.dp, tint = c.accentInk)
        }
        Spacer(Modifier.height(5.dp))
        Text(label, color = c.text, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, maxLines = 2, textAlign = TextAlign.Center)
    }
}

@Composable
fun BridgeSendConfirmDialog(
    recipientName: String,
    pending: ChatDeskPendingAttachment,
    onDismiss: () -> Unit,
    onConfirm: () -> Unit
) {
    val c = dsColors
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("确认发送") },
        text = {
            Column {
                Text("发送到：$recipientName（WhatsApp）", color = c.text, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                Spacer(Modifier.height(7.dp))
                Text(ChatDeskAttachmentPolicy.summary(pending), color = c.text2, fontSize = 13.sp, lineHeight = 19.sp)
                Spacer(Modifier.height(9.dp))
                Text("只有点“发送”才会发出；点“取消”保留当前输入，不会发送任何内容。", color = c.text3, fontSize = 11.5.sp, lineHeight = 16.sp)
            }
        },
        confirmButton = { TextButton(onClick = onConfirm) { Text("发送") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("取消") } }
    )
}
