package com.ctomall.chatdesk

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** Shared layout only: each transport retains its messages, composer and actions. */
@Composable
internal fun ChatPageShell(
    header: @Composable () -> Unit,
    messages: @Composable ColumnScope.() -> Unit,
    composer: @Composable ColumnScope.() -> Unit
) {
    val c = dsColors
    Column(Modifier.fillMaxSize().background(c.bg)) {
        header()
        messages()
        composer()
    }
}

@Composable
internal fun ChatPageHeader(
    avatar: String,
    name: String,
    status: String,
    onBack: () -> Unit,
    onPeer: () -> Unit,
    onCall: (() -> Unit)?,
    onMore: (() -> Unit)?,
    initials: String? = null,
    icon: String? = null,
    online: Boolean = false,
    muted: Boolean = false,
    callDescription: String = "呼叫 $name",
    moreContent: @Composable () -> Unit = {}
) {
    val c = dsColors
    Column(Modifier.fillMaxWidth().background(c.bg)) {
        Row(
            Modifier.fillMaxWidth().heightIn(min = 58.dp).padding(start = 4.dp, end = 5.dp, top = 5.dp, bottom = 5.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            DsIconButton("back", "返回", onBack)
            Row(
                Modifier.weight(1f).clip(RoundedCornerShape(12.dp))
                    .pressClickable(scaleDown = 0.992f, onClick = onPeer)
                    .padding(horizontal = 4.dp, vertical = 2.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                DsAvatar(avatar, initials, name, icon, size = 38.dp, online = online)
                Spacer(Modifier.width(8.dp))
                Column(Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(name, color = c.text, fontSize = 15.5.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        if (muted) {
                            Spacer(Modifier.width(4.dp))
                            AppIcon("bell-off", size = 14.dp, tint = c.text2)
                        }
                    }
                    Text(status, color = c.text2, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
            if (onCall != null) DsIconButton("video", callDescription, onCall, size = 40.dp, iconSize = 24.dp)
            if (onMore != null) Box {
                DsIconButton("more", "会话选项", onMore, size = 40.dp, iconSize = 24.dp)
                moreContent()
            }
        }
        Box(Modifier.fillMaxWidth().height(1.dp).background(c.line))
    }
}
