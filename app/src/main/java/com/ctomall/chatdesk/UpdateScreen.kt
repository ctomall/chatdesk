package com.ctomall.chatdesk

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.time.OffsetDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

@Composable
fun UpdateScreen(store: ChatDeskStore, controller: UpdateController) {
    val c = dsColors
    val context = LocalContext.current
    val snap = controller.state
    LaunchedEffect(Unit) {
        if (snap.state == "idle") {
            controller.hasChecked = true
            controller.check(false)
        }
    }
    val repoUrl = "https://github.com/${BuildConfig.OTA_OWNER}/${BuildConfig.OTA_REPO}"
    Column(Modifier.fillMaxSize().background(c.bg)) {
        DsTopBar(
            title = "在线更新", onBack = { store.goBack() },
            actions = {
                DsIconButton("external", "打开 GitHub Releases", {
                    openExternal(context, controller.releasePageUrl, store)
                })
            }
        )
        Column(
            Modifier.fillMaxSize().verticalScroll(rememberScrollState())
                .padding(bottom = 28.dp)
        ) {
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 20.dp).padding(top = 4.dp, bottom = 1.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    Modifier.size(38.dp).clip(RoundedCornerShape(12.dp)).background(c.accentSoft),
                    contentAlignment = Alignment.Center
                ) { AppIcon("chat", size = 22.dp, tint = c.accentInk) }
                Spacer(Modifier.width(10.dp))
                Column(Modifier.weight(1f)) {
                    Text("ChatDesk", color = c.text, fontSize = 15.5.sp, fontWeight = FontWeight.SemiBold)
                    Text("v${BuildConfig.VERSION_NAME} · build ${BuildConfig.VERSION_CODE}", color = c.text2, fontSize = 12.5.sp, modifier = Modifier.padding(top = 1.dp))
                }
                DsChip("Android")
            }
            UpdateSteps(snap.state)
            Column(Modifier.padding(horizontal = 18.dp).padding(top = 10.dp)) {
                UpdateBody(store, controller, snap, onOpenRelease = { openExternal(context, controller.releasePageUrl, store) })
                Spacer(Modifier.height(13.dp))
                UpdateSourceCard(store, context)
                Spacer(Modifier.height(12.dp))
                Row(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(15.dp)).background(c.surface2).padding(12.dp)
                ) {
                    AppIcon("info", size = 21.dp, tint = c.accentInk)
                    Spacer(Modifier.width(9.dp))
                    Text(
                        "Android 不允许应用静默覆盖安装。“一键升级”会自动完成检查、下载、校验并打开系统安装器，仍需要你在系统弹窗中确认一次。",
                        color = c.text, fontSize = 12.5.sp, lineHeight = 19.sp
                    )
                }
                Spacer(Modifier.height(12.dp))
                Row(
                    Modifier.fillMaxWidth().padding(horizontal = 2.dp),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    AppIcon("link", size = 14.dp, tint = c.text3)
                    Spacer(Modifier.width(4.dp))
                    Text(
                        "github.com/${BuildConfig.OTA_OWNER}/${BuildConfig.OTA_REPO}",
                        color = c.text3, fontSize = 11.sp, fontFamily = FontFamily.Monospace, maxLines = 1
                    )
                }
            }
        }
    }
}

@Composable
private fun UpdateSteps(state: String) {
    val c = dsColors
    val labels = listOf("检查", "下载", "校验", "安装")
    var done = 0
    var current = -1
    when (state) {
        "checking" -> current = 0
        "available" -> done = 1
        "downloading" -> { done = 1; current = 1 }
        "verifying" -> { done = 2; current = 2 }
        "needs_permission", "installing", "ready" -> { done = 3; current = 3 }
        "up_to_date" -> done = 1
        "error" -> current = 0
    }
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 20.dp).padding(top = 15.dp, bottom = 2.dp),
        horizontalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        labels.forEachIndexed { i, label ->
            val isDone = i < done
            val isCurrent = i == current
            Box(
                Modifier.weight(1f).height(30.dp).clip(RoundedCornerShape(10.dp))
                    .background(
                        when {
                            isCurrent -> c.accent
                            isDone -> c.accentSoft
                            else -> c.field
                        }
                    ),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    label,
                    color = when {
                        isCurrent -> c.onAccent
                        isDone -> c.accentInk
                        else -> c.text3
                    },
                    fontSize = 11.5.sp, fontWeight = if (isCurrent || isDone) FontWeight.Bold else FontWeight.Medium
                )
            }
        }
    }
}

@Composable
private fun UpdateBody(store: ChatDeskStore, controller: UpdateController, snap: UpdateUiState, onOpenRelease: () -> Unit) {
    val c = dsColors
    val latest = snap.latest
    val cur = snap.currentVersionName
    val curCode = snap.currentVersionCode
    val total = snap.progressTotal.takeIf { it > 0 } ?: (latest?.sizeBytes ?: 0L)
    val bytes = snap.progressBytes
    val pct = if (total > 0) ((bytes * 100.0 / total).toInt()).coerceIn(0, 100) else 0

    when (snap.state) {
        "checking" -> UpdateStatusCard("checking", icon = "refresh", title = "正在检查更新",
            desc = "正在连接 GitHub Releases，读取最新版本与校验清单…") {}
        "available" -> {
            if (latest == null) {
                UpdateStatusCard("error", icon = "warning", title = "更新未完成", desc = "更新数据不完整，请重试") {
                    UpdateActions {
                        DsButton("重新检查", { controller.check(true) }, kind = ButtonKind.Primary, small = true, icon = "refresh")
                    }
                }
                return
            }
            UpdateStatusCard(
                "available", icon = "sparkle", title = "发现新版本 v${latest.versionName}",
                desc = "当前 v$cur · ${formatBytes(latest.sizeBytes)} · ${formatDate(latest.publishedAt)}"
            ) {
                if (latest.notes.isNotBlank()) {
                    Spacer(Modifier.height(11.dp))
                    Box(
                        Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(c.bgSoft)
                            .border(1.dp, c.line, RoundedCornerShape(14.dp)).padding(12.dp)
                    ) {
                        Text(latest.notes, color = c.text2, fontSize = 12.5.sp, lineHeight = 19.sp)
                    }
                }
                UpdateActions {
                    DsButton("一键升级", { controller.downloadUpdate() }, kind = ButtonKind.Primary, small = true, icon = "download")
                    DsButton("Release 页面", onOpenRelease, kind = ButtonKind.Ghost, small = true)
                }
            }
        }
        "downloading" -> UpdateStatusCard(
            "downloading", icon = "download", spinner = true, title = "正在下载 v${latest?.versionName.orEmpty()}",
            desc = "安装包来自 GitHub Releases；下载完成后会自动校验。"
        ) {
            Spacer(Modifier.height(13.dp))
            UpdateProgress(pct = pct, bytes = bytes, total = total, label = "$pct%")
            UpdateActions {
                DsButton("取消下载", { controller.cancelDownload() }, kind = ButtonKind.Soft, small = true)
            }
        }
        "verifying" -> UpdateStatusCard(
            "verifying", icon = "shield", spinner = true, title = "正在校验安装包",
            desc = "确认 SHA-256、包名、版本号和签名证书与当前应用一致…"
        ) {
            Spacer(Modifier.height(13.dp))
            UpdateProgress(pct = 100, bytes = total, total = total, label = "校验中")
        }
        "needs_permission" -> UpdateStatusCard(
            "needs_permission", icon = "warning", title = "需要允许安装未知应用",
            desc = "Android 会打开本应用的安装权限页。请允许“安装未知应用”，返回后会自动继续。"
        ) {
            Spacer(Modifier.height(11.dp))
            Row(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(c.warnBg).padding(11.dp)
            ) {
                AppIcon("shield", size = 20.dp, tint = c.warnInk)
                Spacer(Modifier.width(8.dp))
                Text("这是 Android 的系统安全限制：应用不能静默安装更新，必须由你确认。", color = c.warnInk, fontSize = 12.sp, lineHeight = 18.sp)
            }
            UpdateActions {
                DsButton("去开启权限", { controller.installUpdate() }, kind = ButtonKind.Primary, small = true)
            }
        }
        "installing" -> UpdateStatusCard(
            "installing", icon = "shield", spinner = true, title = "已打开系统安装器",
            desc = "请在系统界面确认安装。安装完成后重新打开应用即可使用新版。"
        ) {
            Spacer(Modifier.height(11.dp))
            Row(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(c.accentSoft).padding(11.dp)
            ) {
                AppIcon("info", size = 20.dp, tint = c.accentInk)
                Spacer(Modifier.width(8.dp))
                Text("如果安装器没有出现，可点击下方按钮再次打开。", color = c.accentInk, fontSize = 12.sp, lineHeight = 18.sp)
            }
            UpdateActions {
                DsButton("再次打开安装器", { controller.installUpdate() }, kind = ButtonKind.Soft, small = true)
            }
        }
        "ready" -> UpdateStatusCard(
            "ready", icon = "shield", title = "安装包已就绪",
            desc = snap.message.ifBlank { "系统安装器尚未完成安装，可再次打开并确认。" }
        ) {
            UpdateActions {
                DsButton("立即安装", { controller.installUpdate() }, kind = ButtonKind.Primary, small = true, icon = "download")
                DsButton("重新检查", { controller.check(true) }, kind = ButtonKind.Ghost, small = true)
            }
        }
        "up_to_date" -> UpdateStatusCard(
            "up_to_date", icon = "check", title = "当前已是最新版本",
            desc = "已安装 v$cur（build $curCode）· ${relativeChecked(snap.checkedAt)}"
        ) {
            UpdateActions {
                DsButton("重新检查", { controller.check(true) }, kind = ButtonKind.Soft, small = true, icon = "refresh")
                DsButton("浏览所有 Release", onOpenRelease, kind = ButtonKind.Ghost, small = true)
            }
        }
        "error" -> UpdateStatusCard(
            "error", icon = "warning", title = "更新未完成",
            desc = snap.message.ifBlank { "操作失败，请稍后重试" }
        ) {
            UpdateActions {
                if (latest != null) DsButton("重新下载", { controller.downloadUpdate() }, kind = ButtonKind.Primary, small = true)
                DsButton("重新检查", { controller.check(true) }, kind = if (latest != null) ButtonKind.Soft else ButtonKind.Primary, small = true)
            }
        }
        else -> UpdateStatusCard(
            "idle", icon = "refresh", title = "检查 GitHub 更新",
            desc = "从公开仓库的 Latest Release 获取 APK，并在本机校验 SHA-256 与签名证书。"
        ) {
            UpdateActions {
                DsButton("检查更新", { controller.check(true) }, kind = ButtonKind.Primary, small = true, icon = "refresh")
                DsButton("Releases", onOpenRelease, kind = ButtonKind.Ghost, small = true)
            }
        }
    }
}

@Composable
private fun UpdateStatusCard(
    tone: String,
    icon: String,
    title: String,
    desc: String,
    spinner: Boolean = false,
    content: @Composable ColumnScope.() -> Unit
) {
    val c = dsColors
    val artBg = when (tone) {
        "error" -> c.dangerSoft
        "needs_permission" -> c.warnBg
        else -> c.accentSoft
    }
    val artTint = when (tone) {
        "error" -> c.danger
        "needs_permission" -> c.warnInk
        else -> c.accentInk
    }
    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(c.surface)
            .border(1.dp, c.line, RoundedCornerShape(20.dp)).padding(14.dp)
    ) {
        Row(verticalAlignment = Alignment.Top) {
            Box(
                Modifier.size(47.dp).clip(RoundedCornerShape(15.dp)).background(artBg),
                contentAlignment = Alignment.Center
            ) {
                if (spinner) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(23.dp), color = artTint, trackColor = artBg, strokeWidth = 2.6.dp
                    )
                } else {
                    AppIcon(icon, size = 24.dp, tint = artTint)
                }
            }
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(title, color = c.text, fontSize = 19.sp, lineHeight = 24.sp, fontWeight = FontWeight.Bold, letterSpacing = (-0.3).sp)
                Spacer(Modifier.height(3.dp))
                Text(desc, color = c.text2, fontSize = 12.5.sp, lineHeight = 19.sp)
            }
        }
        content()
    }
}

@Composable
private fun ColumnScope.UpdateActions(content: @Composable RowScope.() -> Unit) {
    Spacer(Modifier.height(12.dp))
    Row(
        Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(7.dp), verticalAlignment = Alignment.CenterVertically, content = content
    )
}

@Composable
private fun UpdateProgress(pct: Int, bytes: Long, total: Long, label: String) {
    val c = dsColors
    Box(Modifier.fillMaxWidth().height(7.dp).clip(RoundedCornerShape(4.dp)).background(c.surface2)) {
        if (pct > 0) {
            Box(Modifier.fillMaxWidth(pct / 100f).height(7.dp).clip(RoundedCornerShape(4.dp)).background(c.accent))
        }
    }
    Row(Modifier.fillMaxWidth().padding(top = 5.dp), horizontalArrangement = Arrangement.SpaceBetween) {
        Text("${formatBytes(bytes)} / ${formatBytes(total)}", color = c.text2, fontSize = 11.5.sp)
        Text(label, color = c.text2, fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold)
    }
}

@Composable
private fun UpdateSourceCard(store: ChatDeskStore, context: android.content.Context) {
    val c = dsColors
    val repoUrl = "https://github.com/${BuildConfig.OTA_OWNER}/${BuildConfig.OTA_REPO}"
    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(c.surface)
            .border(1.dp, c.line, RoundedCornerShape(18.dp)).padding(14.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(36.dp).clip(RoundedCornerShape(11.dp)).background(c.accentSoft), contentAlignment = Alignment.Center) {
                AppIcon("chat", size = 20.dp, tint = c.accentInk)
            }
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f)) {
                Text("更新来源", color = c.text, fontSize = 14.5.sp, fontWeight = FontWeight.SemiBold)
                Text("公开仓库的 GitHub Releases", color = c.text2, fontSize = 12.sp, modifier = Modifier.padding(top = 1.dp))
            }
            DsChip("HTTPS", background = c.accentSoft, foreground = c.accentInk)
        }
        Text(
                    "应用优先直连 releases/latest/download/update.json 读取清单与 APK 资产（不依赖容易限流的 GitHub API），失败时才回退 API；下载完成后再在本机做 SHA-256、包名、版本号和签名证书校验。",
            color = c.text2, fontSize = 12.5.sp, lineHeight = 19.sp, modifier = Modifier.padding(top = 11.dp)
        )
        Row(Modifier.padding(top = 5.dp), horizontalArrangement = Arrangement.spacedBy(3.dp)) {
            DsTextButton("打开 Releases", { openExternal(context, "$repoUrl/releases", store) }, fontSize = 12)
            DsTextButton("查看仓库", { openExternal(context, repoUrl, store) }, fontSize = 12)
        }
    }
}

private fun formatBytes(bytes: Long): String {
    if (bytes <= 0) return "0 B"
    val kb = 1024.0
    return when {
        bytes < kb -> "$bytes B"
        bytes < kb * kb -> String.format(Locale.ROOT, "%.1f KB", bytes / kb)
        else -> String.format(Locale.ROOT, "%.2f MB", bytes / (kb * kb))
    }
}

private fun formatDate(value: String): String {
    if (value.isBlank()) return "刚刚发布"
    return try {
        val parsed = OffsetDateTime.parse(value).atZoneSameInstant(ZoneId.systemDefault())
        parsed.format(DateTimeFormatter.ofPattern("yyyy-MM-dd"))
    } catch (_: Exception) {
        value.take(10)
    }
}

private fun relativeChecked(checkedAt: Long): String {
    if (checkedAt <= 0L) return "尚未检查"
    val seconds = ((System.currentTimeMillis() - checkedAt) / 1000).coerceAtLeast(0)
    return when {
        seconds < 60 -> "刚刚检查"
        seconds < 3600 -> "${seconds / 60} 分钟前检查"
        seconds < 86400 -> "${seconds / 3600} 小时前检查"
        else -> "${seconds / 86400} 天前检查"
    }
}
