package com.ctomall.chatdesk

import androidx.compose.foundation.background
import androidx.compose.foundation.Image
import android.graphics.BitmapFactory
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.foundation.layout.heightIn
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
    data object Camera : BridgeAttachAction
    data object Catalog : BridgeAttachAction
    data object QuickReply : BridgeAttachAction
    data object Gallery : BridgeAttachAction
    data object Location : BridgeAttachAction
    data object Contact : BridgeAttachAction
    data object Poll : BridgeAttachAction
}

/** Prototype attachment sheet: four columns of circular actions, with real callbacks and no mock media. */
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
            Modifier.fillMaxWidth().imePadding().navigationBarsPadding().padding(horizontal = 18.dp).padding(bottom = 20.dp)
        ) {
            Text("发送", color = c.text, fontSize = 19.sp, fontWeight = FontWeight.Bold, letterSpacing = (-0.38).sp, modifier = Modifier.padding(bottom = 3.dp))
            Row(Modifier.fillMaxWidth().padding(top = 6.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                BridgeAttachTile("文档", "doc", Color(0xFF8A6ED8), Modifier.weight(1f)) { onAction(BridgeAttachAction.File) }
                BridgeAttachTile("相机", "camera", Color(0xFFE86895), Modifier.weight(1f)) { onAction(BridgeAttachAction.Camera) }
                BridgeAttachTile("相册", "photo", Color(0xFF529FE6), Modifier.weight(1f)) { onAction(BridgeAttachAction.Gallery) }
                BridgeAttachTile("目录", "catalog", Color(0xFF1C1F1A), Modifier.weight(1f)) { onAction(BridgeAttachAction.Catalog) }
            }
            Spacer(Modifier.height(19.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                BridgeAttachTile("快速回复", "bolt", Color(0xFFE9B537), Modifier.weight(1f), iconTint = Color(0xFF2B2008)) { onAction(BridgeAttachAction.QuickReply) }
                BridgeAttachTile("位置", "pin", Color(0xFF2CA660), Modifier.weight(1f)) { onAction(BridgeAttachAction.Location) }
                BridgeAttachTile("联系人", "person", Color(0xFF4E84CF), Modifier.weight(1f)) { onAction(BridgeAttachAction.Contact) }
                BridgeAttachTile("投票", "poll", Color(0xFFEC903D), Modifier.weight(1f)) { onAction(BridgeAttachAction.Poll) }
            }
            Text("最近项目", color = c.text3, fontSize = 11.5.sp, fontWeight = FontWeight.Medium, modifier = Modifier.padding(top = 17.dp, bottom = 9.dp))
            Box(Modifier.fillMaxWidth().height(70.dp), contentAlignment = Alignment.CenterStart) {
                Text("暂无最近项目", color = c.text3, fontSize = 12.sp)
            }
        }
    }
}

@Composable
private fun BridgeAttachTile(
    label: String,
    icon: String,
    circleColor: Color,
    modifier: Modifier = Modifier,
    iconTint: Color = Color.White,
    onClick: () -> Unit
) {
    val c = dsColors
    Column(
        modifier.clip(RoundedCornerShape(20.dp))
            .pressClickable(scaleDown = 0.93f, onClick = onClick)
            .semantics(mergeDescendants = true) { role = Role.Button },
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Box(Modifier.size(58.dp).clip(CircleShape).background(circleColor), contentAlignment = Alignment.Center) {
            AppIcon(icon, size = 26.dp, tint = iconTint)
        }
        Spacer(Modifier.height(8.dp))
        Text(label, color = c.text2, fontSize = 12.sp, fontWeight = FontWeight.Medium, maxLines = 1, textAlign = TextAlign.Center)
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
                if (pending is ChatDeskPendingAttachment.Media && pending.kind == "IMAGE") {
                    val preview = remember(pending.path) {
                        runCatching {
                            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                            BitmapFactory.decodeFile(pending.path, bounds)
                            val options = BitmapFactory.Options().apply { inSampleSize = (maxOf(bounds.outWidth, bounds.outHeight) / 720).coerceAtLeast(1) }
                            BitmapFactory.decodeFile(pending.path, options)?.asImageBitmap()
                        }.getOrNull()
                    }
                    if (preview != null) Image(preview, contentDescription = "待发送图片预览", contentScale = ContentScale.Fit, modifier = Modifier.fillMaxWidth().heightIn(max = 180.dp))
                }
                Text(ChatDeskAttachmentPolicy.summary(pending), color = c.text2, fontSize = 13.sp, lineHeight = 19.sp)
                Spacer(Modifier.height(9.dp))
                Text("只有点“发送”才会发出；点“取消”保留当前输入，不会发送任何内容。", color = c.text3, fontSize = 11.5.sp, lineHeight = 16.sp)
            }
        },
        confirmButton = { TextButton(onClick = onConfirm) { Text("发送") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("取消") } }
    )
}
