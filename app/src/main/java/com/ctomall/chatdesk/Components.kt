package com.ctomall.chatdesk

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

fun appIconVector(name: String): ImageVector = when (name) {
    "chat" -> Icons.Outlined.ChatBubbleOutline
    "call" -> Icons.Outlined.Call
    "status" -> Icons.Outlined.DonutLarge
    "tools" -> Icons.Outlined.Storefront
    "camera" -> Icons.Outlined.CameraAlt
    "more" -> Icons.Outlined.MoreVert
    "search" -> Icons.Outlined.Search
    "archive" -> Icons.Outlined.Archive
    "chevron" -> Icons.Outlined.ChevronRight
    "chevron-down" -> Icons.Outlined.ExpandMore
    "check" -> Icons.Outlined.Check
    "doublecheck" -> Icons.Outlined.DoneAll
    "image" -> Icons.Outlined.Image
    "plus" -> Icons.Outlined.Add
    "back" -> Icons.Outlined.ArrowBack
    "video" -> Icons.Outlined.Videocam
    "mic" -> Icons.Outlined.Mic
    "paperclip" -> Icons.Outlined.AttachFile
    "smile" -> Icons.Outlined.SentimentSatisfied
    "send" -> Icons.Outlined.Send
    "doc" -> Icons.Outlined.InsertDriveFile
    "photo" -> Icons.Outlined.PhotoLibrary
    "catalog" -> Icons.Outlined.GridView
    "bolt" -> Icons.Outlined.Bolt
    "pin" -> Icons.Outlined.LocationOn
    "person" -> Icons.Outlined.Person
    "poll" -> Icons.Outlined.Poll
    "clock" -> Icons.Outlined.Schedule
    "keypad" -> Icons.Outlined.Dialpad
    "heart" -> Icons.Outlined.Favorite
    "call-out" -> Icons.Outlined.CallMade
    "call-in" -> Icons.Outlined.CallReceived
    "call-miss" -> Icons.Outlined.PhoneMissed
    "bell" -> Icons.Outlined.Notifications
    "bell-off" -> Icons.Outlined.NotificationsOff
    "block" -> Icons.Outlined.Block
    "flag" -> Icons.Outlined.Flag
    "lock" -> Icons.Outlined.Lock
    "device" -> Icons.Outlined.Devices
    "key" -> Icons.Outlined.VpnKey
    "list" -> Icons.Outlined.FormatListBulleted
    "calendar" -> Icons.Outlined.CalendarMonth
    "storage" -> Icons.Outlined.Storage
    "link" -> Icons.Outlined.Link
    "info" -> Icons.Outlined.Info
    "users" -> Icons.Outlined.Groups
    "user-plus" -> Icons.Outlined.PersonAdd
    "share" -> Icons.Outlined.Share
    "qr" -> Icons.Outlined.QrCode2
    "external" -> Icons.Outlined.OpenInNew
    "refresh" -> Icons.Outlined.Refresh
    "shield" -> Icons.Outlined.VerifiedUser
    "warning" -> Icons.Outlined.WarningAmber
    "download" -> Icons.Outlined.Download
    "settings" -> Icons.Outlined.Settings
    "megaphone" -> Icons.Outlined.Campaign
    "pencil" -> Icons.Outlined.DriveFileRenameOutline
    "moon" -> Icons.Outlined.DarkMode
    "sun" -> Icons.Outlined.LightMode
    "close" -> Icons.Outlined.Close
    "copy" -> Icons.Outlined.ContentCopy
    "globe" -> Icons.Outlined.Public
    "sparkle" -> Icons.Outlined.AutoAwesome
    "speaker" -> Icons.Outlined.VolumeUp
    "folder" -> Icons.Outlined.Folder
    "backspace" -> Icons.Outlined.Backspace
    "delete" -> Icons.Outlined.Delete
    else -> Icons.Outlined.Info
}

@Composable
fun AppIcon(name: String, modifier: Modifier = Modifier, size: Dp = 24.dp, tint: Color = LocalContentColor.current) {
    Icon(appIconVector(name), contentDescription = null, modifier = modifier.size(size), tint = tint)
}

@Composable
fun Modifier.pressClickable(
    enabled: Boolean = true,
    scaleDown: Float = 0.97f,
    pressedTint: Color? = null,
    role: Role? = null,
    onClickLabel: String? = null,
    onClick: () -> Unit
): Modifier {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed && enabled) scaleDown else 1f,
        animationSpec = if (pressed) DsMotion.PressSpring else DsMotion.ReleaseSpring,
        label = "pressScale"
    )
    val tint by animateColorAsState(
        targetValue = if (pressed && enabled) pressedTint ?: dsColors.press else Color.Transparent,
        animationSpec = tween(DsMotion.TINT_MS),
        label = "pressTint"
    )
    return this
        .graphicsLayer { scaleX = scale; scaleY = scale }
        .drawBehind { if (tint.alpha > 0f) drawRect(color = tint) }
        .clickable(
            interactionSource = interaction,
            indication = LocalIndication.current,
            enabled = enabled,
            role = role,
            onClickLabel = onClickLabel,
            onClick = onClick
        )
}

fun initialOf(name: String?): String {
    val n = name?.trim().orEmpty()
    if (n.isEmpty()) return "?"
    val words = n.split(Regex("\\s+")).filter { it.isNotEmpty() }
    if (words.size >= 2) return (words[0].first() + "" + words[1].first()).uppercase()
    return n.take(2)
}

@Composable
private fun avatarColors(kind: String): Pair<Color, Color> = when (kind) {
    "biz" -> Color(0xFF38D977) to Color(0xFF17A852)
    "coral" -> Color(0xFFF3AC8F) to Color(0xFFDC7A62)
    "sage" -> Color(0xFF8A9D79) to Color(0xFF566D50)
    "sky" -> Color(0xFF8FB3D6) to Color(0xFF4E7DAE)
    "pink" -> Color(0xFFF5AFC4) to Color(0xFFDC7B9C)
    "violet" -> Color(0xFFADA3DF) to Color(0xFF7B6DBB)
    "gold" -> Color(0xFFE2BA6B) to Color(0xFFB98A39)
    "rose" -> Color(0xFFF2A4A4) to Color(0xFFD46E7D)
    "blue" -> Color(0xFF85C6D8) to Color(0xFF438BA4)
    else -> Color(0xFF8A9D79) to Color(0xFF566D50)
}

@Composable
fun DsAvatar(
    avatar: String,
    initials: String? = null,
    name: String? = null,
    icon: String? = null,
    size: Dp = 50.dp,
    online: Boolean = false,
    borderWidth: Dp = 0.dp,
    borderColor: Color = dsColors.bg,
    modifier: Modifier = Modifier
) {
    val c = dsColors
    val isInk = avatar == "ink"
    val iconName = icon ?: if (avatar == "biz") "chat" else null
    val (a, b) = avatarColors(avatar)
    val inkColor = when {
        avatar == "gold" -> Color(0xFF3D2B08)
        isInk -> Color(0xFFF8F2E2)
        else -> Color.White
    }
    Box(
        modifier = modifier
            .size(size)
            .clip(CircleShape)
            .background(if (isInk) SolidColor(Color(0xFF171915)) else Brush.linearGradient(listOf(a, b)))
            .then(if (borderWidth > 0.dp) Modifier.border(borderWidth, borderColor, CircleShape) else Modifier),
        contentAlignment = Alignment.Center
    ) {
        if (iconName != null) {
            Icon(
                appIconVector(iconName), contentDescription = null,
                tint = inkColor, modifier = Modifier.size(size * 0.5f)
            )
        } else {
            Text(
                text = initials?.takeIf { it.isNotBlank() } ?: initialOf(name),
                color = inkColor,
                fontSize = (size.value * if (isInk) 0.46f else 0.34f).sp,
                fontWeight = FontWeight.Bold,
                fontFamily = if (isInk) FontFamily.Serif else FontFamily.Default,
                maxLines = 1
            )
        }
        if (online) {
            Box(
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(end = size * 0.02f, bottom = size * 0.02f)
                    .size(12.dp)
                    .background(c.bg, CircleShape)
                    .padding(2.dp)
                    .background(Color(0xFF2DCB72), CircleShape)
            )
        }
    }
}

@Composable
fun DsAvatarStack(modifier: Modifier = Modifier) {
    val c = dsColors
    Box(modifier.width(54.dp).height(50.dp)) {
        DsAvatar("coral", initials = "NL", size = 35.dp, borderWidth = 2.dp, borderColor = c.bg, modifier = Modifier.offset(x = 0.dp))
        DsAvatar("sage", icon = "chat", size = 35.dp, borderWidth = 2.dp, borderColor = c.bg, modifier = Modifier.offset(x = 16.dp))
        DsAvatar("pink", icon = "users", size = 35.dp, borderWidth = 2.dp, borderColor = c.bg, modifier = Modifier.offset(x = 32.dp))
    }
}

@Composable
fun DsIconButton(
    icon: String,
    contentDescription: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    size: Dp = 44.dp,
    iconSize: Dp = 24.dp,
    tint: Color = dsColors.text,
    background: Color = Color.Transparent
) {
    Box(
        modifier = modifier
            .size(size)
            .clip(CircleShape)
            .background(background)
            .pressClickable(scaleDown = 0.88f, onClickLabel = contentDescription, onClick = onClick)
            .semantics { this.contentDescription = contentDescription },
        contentAlignment = Alignment.Center
    ) {
        AppIcon(icon, size = iconSize, tint = tint)
    }
}

@Composable
fun DsChip(
    text: String,
    modifier: Modifier = Modifier,
    background: Color = dsColors.surface2,
    foreground: Color = dsColors.text2,
    fontSize: Int = 11
) {
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(999.dp))
            .background(background)
            .padding(horizontal = 8.dp, vertical = 5.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(text, color = foreground, fontSize = fontSize.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
    }
}

enum class ButtonKind { Primary, Accent, Soft, Ghost, Danger }

@Composable
fun DsButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    kind: ButtonKind = ButtonKind.Primary,
    icon: String? = null,
    enabled: Boolean = true,
    small: Boolean = false
) {
    val c = dsColors
    val (bg, fg) = when (kind) {
        ButtonKind.Primary -> c.text to c.bg
        ButtonKind.Accent -> c.accent to c.onAccent
        ButtonKind.Soft -> c.surface2 to c.text
        ButtonKind.Ghost -> Color.Transparent to c.accentInk
        ButtonKind.Danger -> c.danger to Color.White
    }
    val height = if (small) 38.dp else 46.dp
    val radius = if (small) 19.dp else 23.dp
    val paddingH = if (small) 14.dp else 19.dp
    val fontSize = if (small) 13.sp else 14.5.sp
    // Color.Transparent.copy(alpha = 1f) becomes opaque black; keep ghost buttons fully transparent.
    val resolvedBg = if (kind == ButtonKind.Ghost) Color.Transparent else bg.copy(alpha = if (enabled) 1f else 0.45f)
    val pressedTint = when (kind) {
        ButtonKind.Ghost -> c.accent.copy(alpha = .10f)
        ButtonKind.Soft -> c.press
        else -> c.bg.copy(alpha = .14f)
    }
    Row(
        modifier = modifier
            .height(height)
            .clip(RoundedCornerShape(radius))
            .background(resolvedBg)
            .pressClickable(enabled = enabled, scaleDown = 0.955f, pressedTint = pressedTint, onClick = onClick)
            .padding(horizontal = paddingH),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center
    ) {
        if (icon != null) {
            AppIcon(icon, size = if (small) 18.dp else 20.dp, tint = fg.copy(alpha = if (enabled) 1f else 0.55f))
            Spacer(Modifier.width(6.dp))
        }
        Text(
            text,
            color = fg.copy(alpha = if (enabled) 1f else 0.55f),
            fontSize = fontSize,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1
        )
    }
}

@Composable
fun DsTextButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    color: Color = dsColors.accentInk,
    fontSize: Int = 14
) {
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .pressClickable(scaleDown = 0.96f, onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 8.dp)
    ) {
        Text(text, color = color, fontSize = fontSize.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
    }
}

@Composable
fun DsSwitch(checked: Boolean, onChange: (Boolean) -> Unit, modifier: Modifier = Modifier, label: String = "") {
    val c = dsColors
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val trackColor by animateColorAsState(
        targetValue = if (checked) c.accent else c.surface3,
        animationSpec = tween(DsMotion.TOGGLE_MS),
        label = "switchTrack"
    )
    val thumbWidth by animateDpAsState(
        targetValue = if (pressed) 27.dp else 22.dp,
        animationSpec = DsMotion.ThumbSpring,
        label = "switchThumbWidth"
    )
    val thumbX by animateDpAsState(
        targetValue = if (checked) 43.dp - thumbWidth else 3.dp,
        animationSpec = DsMotion.ThumbSpring,
        label = "switchThumbX"
    )
    Box(
        modifier = modifier
            .width(46.dp)
            .height(28.dp)
            .clip(RoundedCornerShape(15.dp))
            .background(trackColor)
            .toggleable(
                value = checked,
                interactionSource = interaction,
                indication = LocalIndication.current,
                role = Role.Switch,
                onValueChange = onChange
            )
            .semantics { if (label.isNotBlank()) contentDescription = label },
        contentAlignment = Alignment.CenterStart
    ) {
        Box(
            modifier = Modifier
                .offset(x = thumbX)
                .size(width = thumbWidth, height = 22.dp)
                .shadow(1.5.dp, CircleShape, clip = false)
                .background(Color.White, CircleShape)
        )
    }
}

@Composable
fun DsSearchField(
    value: String,
    onValueChange: (String) -> Unit,
    modifier: Modifier = Modifier,
    placeholder: String = "搜索…",
    leadingIcon: String = "search",
    onImeSearch: (() -> Unit)? = null
) {
    val c = dsColors
    var focused by remember { mutableStateOf(false) }
    val shape = RoundedCornerShape(24.dp)
    val fieldColor by animateColorAsState(
        targetValue = if (focused) c.surface else c.field,
        animationSpec = tween(DsMotion.FOCUS_MS),
        label = "searchSurface"
    )
    val borderColor by animateColorAsState(
        targetValue = if (focused) c.accentInk.copy(alpha = .72f) else c.line,
        animationSpec = tween(DsMotion.FOCUS_MS),
        label = "searchBorder"
    )
    val iconTint by animateColorAsState(
        targetValue = if (focused) c.accentInk else c.text2,
        animationSpec = tween(DsMotion.FOCUS_MS),
        label = "searchIconTint"
    )
    val iconScale by animateFloatAsState(
        targetValue = if (focused) 1.08f else 1f,
        animationSpec = DsMotion.ReleaseSpring,
        label = "searchIconScale"
    )
    Row(
        modifier = modifier
            .fillMaxWidth()
            .height(48.dp)
            .clip(shape)
            .background(fieldColor)
            .border(1.3.dp, borderColor, shape)
            .padding(horizontal = 16.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(Modifier.graphicsLayer { scaleX = iconScale; scaleY = iconScale }) {
            AppIcon(leadingIcon, size = 22.dp, tint = iconTint)
        }
        Spacer(Modifier.width(10.dp))
        Box(Modifier.weight(1f)) {
            if (value.isEmpty()) {
                Text(placeholder, color = c.text2.copy(alpha = .88f), fontSize = 15.5.sp)
            }
            BasicTextField(
                value = value,
                onValueChange = onValueChange,
                textStyle = TextStyle(color = c.text, fontSize = 15.5.sp),
                cursorBrush = SolidColor(c.accentInk),
                singleLine = true,
                modifier = Modifier.fillMaxWidth().onFocusChanged { focused = it.isFocused },
                keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(
                    imeAction = if (onImeSearch != null) ImeAction.Search else ImeAction.Default
                ),
                keyboardActions = androidx.compose.foundation.text.KeyboardActions(
                    onSearch = { onImeSearch?.invoke() }
                )
            )
        }
    }
}

@Composable
fun DsEmptyState(icon: String, title: String, description: String, modifier: Modifier = Modifier) {
    val c = dsColors
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 28.dp, vertical = 46.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(
            Modifier.size(64.dp).background(c.surface2, CircleShape),
            contentAlignment = Alignment.Center
        ) { AppIcon(icon, size = 28.dp, tint = c.text3) }
        Spacer(Modifier.height(12.dp))
        Text(title, color = c.text, fontSize = 17.sp, fontWeight = FontWeight.SemiBold)
        Spacer(Modifier.height(5.dp))
        Text(description, color = c.text2, fontSize = 13.sp, lineHeight = 20.sp, textAlign = TextAlign.Center, maxLines = 3)
    }
}

@Composable
fun DsSectionHeading(text: String, modifier: Modifier = Modifier, top: Dp = 22.dp, bottom: Dp = 8.dp) {
    Text(
        text,
        color = dsColors.text,
        fontSize = 19.sp,
        fontWeight = FontWeight.Bold,
        letterSpacing = (-0.4).sp,
        modifier = modifier.padding(start = 20.dp, end = 20.dp, top = top, bottom = bottom)
    )
}

@Composable
fun DsCard(
    modifier: Modifier = Modifier,
    background: Color = dsColors.surface,
    border: Boolean = true,
    content: @Composable () -> Unit
) {
    val c = dsColors
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(19.dp))
            .background(background)
            .then(if (border) Modifier.border(1.dp, c.line, RoundedCornerShape(19.dp)) else Modifier)
            .padding(16.dp)
    ) { content() }
}

@Composable
fun DsTopBar(
    title: String,
    modifier: Modifier = Modifier,
    large: Boolean = false,
    onBack: (() -> Unit)? = null,
    actions: @Composable RowScope.() -> Unit = {}
) {
    val c = dsColors
    Row(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = if (large) 62.dp else 58.dp)
            .padding(start = if (onBack != null) 5.dp else 20.dp, end = 8.dp, top = if (large) 8.dp else 6.dp, bottom = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (onBack != null) {
            DsIconButton("back", "返回", onBack, size = 44.dp)
            Spacer(Modifier.width(3.dp))
        }
        Text(
            title,
            color = c.text,
            fontSize = if (large) 30.sp else 22.sp,
            fontWeight = if (large) FontWeight.ExtraBold else FontWeight.Bold,
            letterSpacing = if (large) (-1.0).sp else (-0.4).sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f)
        )
        Box(contentAlignment = Alignment.Center) {
            Row(verticalAlignment = Alignment.CenterVertically) { actions() }
        }
    }
}

@Composable
fun DsFAB(icon: String, contentDescription: String, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val c = dsColors
    Box(
        modifier = modifier
            .size(58.dp)
            .shadow(10.dp, RoundedCornerShape(18.dp))
            .clip(RoundedCornerShape(18.dp))
            .background(c.fab)
            .pressClickable(scaleDown = 0.9f, pressedTint = c.bg.copy(alpha = .14f), onClickLabel = contentDescription, onClick = onClick)
            .semantics { this.contentDescription = contentDescription },
        contentAlignment = Alignment.Center
    ) { AppIcon(icon, size = 27.dp, tint = c.fabInk) }
}

@Composable
fun DsSwitchRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier
) {
    val c = dsColors
    Row(
        modifier = modifier.fillMaxWidth().padding(vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, color = c.text, fontSize = 15.sp, fontWeight = FontWeight.Medium)
            if (subtitle.isNotBlank()) {
                Text(subtitle, color = c.text2, fontSize = 12.5.sp, lineHeight = 18.sp, modifier = Modifier.padding(top = 2.dp))
            }
        }
        Spacer(Modifier.width(12.dp))
        DsSwitch(checked, onChange, label = title)
    }
}

@Composable
fun DsSettingsRow(
    icon: String,
    title: String,
    subtitle: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    trailing: (@Composable () -> Unit)? = null
) {
    val c = dsColors
    Row(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 62.dp)
            .pressClickable(scaleDown = 0.992f, onClick = onClick)
            .padding(horizontal = 20.dp, vertical = 11.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(Modifier.width(28.dp), contentAlignment = Alignment.CenterStart) {
            AppIcon(icon, size = 25.dp, tint = c.text2)
        }
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text(title, color = c.text, fontSize = 16.sp, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (subtitle.isNotBlank()) {
                Text(subtitle, color = c.text2, fontSize = 13.sp, lineHeight = 18.sp, modifier = Modifier.padding(top = 2.dp), maxLines = 2, overflow = TextOverflow.Ellipsis)
            }
        }
        Spacer(Modifier.width(8.dp))
        if (trailing != null) trailing() else AppIcon("chevron", size = 21.dp, tint = c.text3)
    }
}

@Composable
fun DsActionRow(icon: String, title: String, subtitle: String = "", danger: Boolean = false, onClick: () -> Unit) {
    val c = dsColors
    val tint = if (danger) c.danger else c.text
    Row(
        Modifier.fillMaxWidth().pressClickable(scaleDown = 0.992f, onClick = onClick).padding(horizontal = 20.dp, vertical = 13.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        AppIcon(icon, size = 23.dp, tint = if (danger) c.danger else c.text2)
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text(title, color = tint, fontSize = 15.5.sp, fontWeight = FontWeight.Medium)
            if (subtitle.isNotBlank()) Text(subtitle, color = if (danger) c.danger.copy(alpha = .75f) else c.text2, fontSize = 12.5.sp)
        }
    }
}

fun storyGradient(bg: String): List<Color> = when (bg) {
    "sunset" -> listOf(Color(0xFFF5B06A), Color(0xFFEE786B), Color(0xFFA23E75))
    "forest" -> listOf(Color(0xFF234F3C), Color(0xFF2E8562), Color(0xFF77B88C))
    "ocean" -> listOf(Color(0xFF133D5D), Color(0xFF2B78A0), Color(0xFF83C6D8))
    "lilac" -> listOf(Color(0xFF4E427E), Color(0xFF8B74C3), Color(0xFFD8B4E6))
    "sand" -> listOf(Color(0xFF5E4B35), Color(0xFFB98C5A), Color(0xFFE6C89E))
    "night" -> listOf(Color(0xFF121924), Color(0xFF26374B), Color(0xFF6E7E95))
    else -> listOf(Color(0xFF0D4F46), Color(0xFF1F8B7C), Color(0xFF8ED9CC))
}

fun photoGradient(variant: String): List<Color> = when (variant) {
    "g2" -> listOf(Color(0xFFF3BA76), Color(0xFFD77A61), Color(0xFF7E3853))
    "g3" -> listOf(Color(0xFFC4D295), Color(0xFF718D55), Color(0xFF2D4D3E))
    "g4" -> listOf(Color(0xFFD8BBE7), Color(0xFF987CBB), Color(0xFF4A3E73))
    else -> listOf(Color(0xFF7EB1D1), Color(0xFF33608E), Color(0xFF16304D))
}
