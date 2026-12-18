package com.ctomall.chatdesk

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay

@Composable
fun StoryViewer(store: ChatDeskStore) {
    val index = store.storyIndex ?: return
    val statuses = store.data.statuses
    if (index !in statuses.indices) {
        LaunchedEffect(Unit) { store.closeStory() }
        return
    }
    val status = statuses[index]
    var progress by remember(index) { mutableStateOf(0f) }
    LaunchedEffect(index) {
        progress = 0f
        val start = System.currentTimeMillis()
        val duration = 5000L
        while (true) {
            val elapsed = System.currentTimeMillis() - start
            progress = (elapsed.toFloat() / duration).coerceIn(0f, 1f)
            if (progress >= 1f) break
            delay(33)
        }
        if (store.storyIndex == index) store.nextStory()
    }
    Box(Modifier.fillMaxSize().background(Brush.verticalGradient(storyGradient(status.bg)))) {
        Canvas(Modifier.fillMaxSize()) {
            drawCircle(Color.White.copy(alpha = .14f), radius = size.width * .52f, center = Offset(size.width * .88f, size.height * .23f))
            drawCircle(Color.White.copy(alpha = .08f), radius = size.width * .34f, center = Offset(size.width * .13f, size.height * .65f))
            drawCircle(Color.White.copy(alpha = .20f), radius = size.width * .30f, center = Offset(size.width * .84f, size.height * .76f), style = androidx.compose.ui.graphics.drawscope.Stroke(1.dp.toPx()))
        }
        Box(
            Modifier.fillMaxSize().background(
                Brush.verticalGradient(listOf(Color.Black.copy(alpha = .12f), Color.Transparent, Color.Black.copy(alpha = .48f)))
            )
        )
        val leftInteraction = remember { MutableInteractionSource() }
        val rightInteraction = remember { MutableInteractionSource() }
        Row(Modifier.fillMaxSize()) {
            Box(
                Modifier.weight(.32f).fillMaxHeight()
                    .clickable(interactionSource = leftInteraction, indication = null) { store.prevStory() }
            )
            Box(
                Modifier.weight(.68f).fillMaxHeight()
                    .clickable(interactionSource = rightInteraction, indication = null) { store.nextStory() }
            )
        }
        Column(Modifier.fillMaxSize().padding(horizontal = 14.dp).padding(top = 7.dp, bottom = 22.dp)) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                statuses.forEachIndexed { i, _ ->
                    Box(Modifier.weight(1f).height(2.5.dp).clip(RoundedCornerShape(2.dp)).background(Color.White.copy(alpha = .28f))) {
                        val f = when {
                            i < index -> 1f
                            i == index -> progress
                            else -> 0f
                        }
                        if (f > 0f) Box(Modifier.fillMaxWidth(f).fillMaxHeight().background(Color.White))
                    }
                }
            }
            Spacer(Modifier.height(9.dp))
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                DsAvatar(status.avatar, status.initials, status.name, status.icon, size = 34.dp, borderWidth = 2.dp, borderColor = Color.White.copy(alpha = .85f))
                Spacer(Modifier.width(9.dp))
                Column(Modifier.weight(1f)) {
                    Text(status.name, color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(status.time, color = Color.White.copy(alpha = .72f), fontSize = 11.sp)
                }
                DsIconButton("close", "关闭近况", { store.closeStory() }, tint = Color.White, iconSize = 25.dp)
            }
            Box(Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.Center) {
                Text(
                    status.glyph, color = Color.White.copy(alpha = .82f),
                    fontSize = (if (status.glyph.length > 2) 84 else 96).sp,
                    fontFamily = FontFamily.Serif, fontWeight = FontWeight.Bold,
                    maxLines = 1, textAlign = TextAlign.Center
                )
            }
            Column(Modifier.fillMaxWidth().padding(horizontal = 8.dp)) {
                Text(status.caption, color = Color.White, fontSize = 24.sp, lineHeight = 32.sp, fontWeight = FontWeight.Bold, letterSpacing = (-0.4).sp)
                Spacer(Modifier.height(4.dp))
                Text("本机近况 · 不会上传", color = Color.White.copy(alpha = .68f), fontSize = 12.sp)
                Spacer(Modifier.height(10.dp))
                Row(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(23.dp)).background(Color.White.copy(alpha = .14f))
                        .pressClickable(scaleDown = 0.985f, onClick = { store.showToast("近况仅本机展示，不接收回复") })
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("近况仅本机可见", color = Color.White.copy(alpha = .70f), fontSize = 14.sp, modifier = Modifier.weight(1f))
                    AppIcon("lock", size = 19.dp, tint = Color.White.copy(alpha = .75f))
                }
            }
        }
    }
}

@Composable
fun CallOverlay(store: ChatDeskStore) {
    val call = store.call ?: return
    val darkBg = listOf(Color(0xFF0B2118), Color(0xFF15382C), Color(0xFF07110D))
    Box(Modifier.fillMaxSize().background(Brush.verticalGradient(darkBg))) {
        Column(Modifier.fillMaxSize().padding(horizontal = 24.dp).padding(top = 22.dp, bottom = 30.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            AppIcon("shield", size = 20.dp, tint = Color.White.copy(alpha = .65f))
            Spacer(Modifier.height(5.dp))
            Text("系统拨号交接", color = Color.White.copy(alpha = .60f), fontSize = 12.sp, letterSpacing = .6.sp)
            Spacer(Modifier.weight(1f))
            Box(Modifier.size(164.dp), contentAlignment = Alignment.Center) {
                DsAvatar(
                    call.target.avatar, call.target.initials, call.target.name, call.target.icon,
                    size = 112.dp, borderWidth = 3.dp, borderColor = Color.White.copy(alpha = .78f)
                )
            }
            Spacer(Modifier.height(14.dp))
            Text(call.target.name, color = Color.White, fontSize = 29.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = (-0.6).sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (!call.target.phone.isNullOrBlank()) {
                Text(call.target.phone, color = Color.White.copy(alpha = .60f), fontSize = 14.sp, modifier = Modifier.padding(top = 4.dp))
            }
            Spacer(Modifier.height(11.dp))
            Text(
                "已请求打开系统拨号器",
                color = Color.White.copy(alpha = .86f), fontSize = 15.sp, fontWeight = FontWeight.Medium
            )
            Spacer(Modifier.height(10.dp))
            Text(
                "请在系统拨号器中确认号码并手动拨出。本应用不直接拨号，也无法读取是否接通、通话时长或录音。",
                color = Color.White.copy(alpha = .62f), fontSize = 12.5.sp, lineHeight = 19.sp, textAlign = TextAlign.Center
            )
            Spacer(Modifier.weight(1f))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(
                    Modifier.weight(1f).height(52.dp).clip(RoundedCornerShape(26.dp))
                        .background(Color.White.copy(alpha = .16f))
                        .pressClickable(scaleDown = 0.97f, onClick = { store.startCall(call.target) }),
                    contentAlignment = Alignment.Center
                ) { Text("再次打开拨号器", color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.SemiBold) }
                Box(
                    Modifier.weight(1f).height(52.dp).clip(RoundedCornerShape(26.dp))
                        .background(Color(0xFFD64851))
                        .pressClickable(scaleDown = 0.97f, onClick = { store.endCall() }),
                    contentAlignment = Alignment.Center
                ) { Text("返回 ChatDesk", color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.SemiBold) }
            }
            Spacer(Modifier.height(22.dp))
            Text("拨号记录只表示已请求打开系统拨号器", color = Color.White.copy(alpha = .46f), fontSize = 11.5.sp)
        }
    }
}

@Composable
fun ToastLayer(store: ChatDeskStore) {
    val current = store.toast
    val c = dsColors
    var lastToast by remember { mutableStateOf<ToastInfo?>(null) }
    LaunchedEffect(current?.id) {
        if (current != null) lastToast = current
    }
    val displayed = current ?: lastToast
    Box(Modifier.fillMaxSize().padding(bottom = 86.dp), contentAlignment = Alignment.BottomCenter) {
        AnimatedVisibility(
            visible = current != null,
            enter = fadeIn(tween(DsMotion.TOAST_ENTER_MS)) +
                slideInVertically(spring(dampingRatio = 0.68f, stiffness = 560f)) { it / 2 } +
                scaleIn(tween(DsMotion.TOAST_ENTER_MS), initialScale = .96f),
            exit = fadeOut(tween(DsMotion.TOAST_EXIT_MS)) +
                slideOutVertically(tween(DsMotion.TOAST_EXIT_MS)) { it / 3 } +
                scaleOut(tween(DsMotion.TOAST_EXIT_MS), targetScale = .97f)
        ) {
            if (displayed != null) {
                Box(
                    Modifier.padding(horizontal = 24.dp).widthIn(max = 340.dp).clip(RoundedCornerShape(20.dp))
                        .background(c.toastBg).padding(horizontal = 17.dp, vertical = 11.dp)
                ) {
                    Text(displayed.text, color = c.toastInk, fontSize = 13.sp, fontWeight = FontWeight.Medium, textAlign = TextAlign.Center)
                }
            }
        }
    }
}
