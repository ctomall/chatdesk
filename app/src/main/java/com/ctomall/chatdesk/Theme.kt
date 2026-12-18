package com.ctomall.chatdesk

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.shape.RoundedCornerShape

data class DsColors(
    val isDark: Boolean,
    val bg: Color,
    val bgSoft: Color,
    val surface: Color,
    val surfaceElev: Color,
    val surface2: Color,
    val surface3: Color,
    val press: Color,
    val text: Color,
    val text2: Color,
    val text3: Color,
    val line: Color,
    val lineStrong: Color,
    val accent: Color,
    val accentInk: Color,
    val accentSoft: Color,
    val onAccent: Color,
    val danger: Color,
    val dangerSoft: Color,
    val check: Color,
    val navBg: Color,
    val navActive: Color,
    val field: Color,
    val fab: Color,
    val fabInk: Color,
    val menu: Color,
    val chatBg: Color,
    val bubbleThem: Color,
    val bubbleMe: Color,
    val bubbleMeInk: Color,
    val warnBg: Color,
    val warnInk: Color,
    val warnLine: Color,
    val dayChip: Color,
    val toastBg: Color,
    val toastInk: Color,
    val scrim: Color,
    val ok: Color,
    val onOk: Color
)

val LightDsColors = DsColors(
    isDark = false,
    bg = Color(0xFFF8F8F3),
    bgSoft = Color(0xFFF2F2EC),
    surface = Color(0xFFFFFFFF),
    surfaceElev = Color(0xFFFFFEFA),
    surface2 = Color(0xFFEEEDE7),
    surface3 = Color(0xFFE4E2DA),
    press = Color(0x0D181A15),
    text = Color(0xFF151713),
    text2 = Color(0xFF666A61),
    text3 = Color(0xFF8E9288),
    line = Color(0x16151713),
    lineStrong = Color(0x29151713),
    accent = Color(0xFF0B7558),
    accentInk = Color(0xFF0B7558),
    accentSoft = Color(0xFFDBF3E6),
    onAccent = Color(0xFFFFFFFF),
    danger = Color(0xFFB3263F),
    dangerSoft = Color(0xFFFDECEF),
    check = Color(0xFF3B86D1),
    navBg = Color(0xFFFBFBF7),
    navActive = Color(0xFFE8E7E0),
    field = Color(0xFFEFEEE8),
    fab = Color(0xFF151713),
    fabInk = Color(0xFFFFFFFF),
    menu = Color(0xFFFFFEFA),
    chatBg = Color(0xFFEFEDE5),
    bubbleThem = Color(0xFFFFFFFF),
    bubbleMe = Color(0xFFD8F8D2),
    bubbleMeInk = Color(0xFF163018),
    warnBg = Color(0xFFFFF5D8),
    warnInk = Color(0xFF6E5200),
    warnLine = Color(0xFFEFD58D),
    dayChip = Color(0xADFFFFFF),
    toastBg = Color(0xED151713),
    toastInk = Color(0xFFFFFFFF),
    scrim = Color(0x5C0D0F0C),
    ok = Color(0xFF0E7B5A),
    onOk = Color(0xFFFFFFFF)
)

val DarkDsColors = DsColors(
    isDark = true,
    bg = Color(0xFF101210),
    bgSoft = Color(0xFF151814),
    surface = Color(0xFF1A1D18),
    surfaceElev = Color(0xFF20241D),
    surface2 = Color(0xFF252921),
    surface3 = Color(0xFF30352B),
    press = Color(0x0FF0F2EA),
    text = Color(0xFFF0F2EA),
    text2 = Color(0xFFA9AFA1),
    text3 = Color(0xFF7E8578),
    line = Color(0x17F0F2EA),
    lineStrong = Color(0x2BF0F2EA),
    accent = Color(0xFF34C68A),
    accentInk = Color(0xFF72DFB0),
    accentSoft = Color(0xFF143E2C),
    onAccent = Color(0xFF061E13),
    danger = Color(0xFFFF8997),
    dangerSoft = Color(0xFF42232A),
    check = Color(0xFF78B5FF),
    navBg = Color(0xFF151814),
    navActive = Color(0xFF262B23),
    field = Color(0xFF1E221C),
    fab = Color(0xFFF0F2EA),
    fabInk = Color(0xFF11140F),
    menu = Color(0xFF22261F),
    chatBg = Color(0xFF0B130F),
    bubbleThem = Color(0xFF1D221C),
    bubbleMe = Color(0xFF1C5138),
    bubbleMeInk = Color(0xFFEDF6EE),
    warnBg = Color(0xFF3A3217),
    warnInk = Color(0xFFFFE08A),
    warnLine = Color(0xFF61521E),
    dayChip = Color(0x57000000),
    toastBg = Color(0xFFF0F2EA),
    toastInk = Color(0xFF151713),
    scrim = Color(0x99000000),
    ok = Color(0xFF4FD29B),
    onOk = Color(0xFF061E13)
)

val LocalDsColors = staticCompositionLocalOf { LightDsColors }

val dsColors: DsColors
    @Composable
    @ReadOnlyComposable
    get() = LocalDsColors.current

@Composable
fun ChatDeskTheme(darkTheme: Boolean = isSystemInDarkTheme(), content: @Composable () -> Unit) {
    val c = if (darkTheme) DarkDsColors else LightDsColors
    val material = if (darkTheme) {
        darkColorScheme(
            primary = c.accent,
            onPrimary = c.onAccent,
            primaryContainer = c.accentSoft,
            onPrimaryContainer = c.accentInk,
            background = c.bg,
            onBackground = c.text,
            surface = c.surface,
            onSurface = c.text,
            surfaceVariant = c.surface2,
            onSurfaceVariant = c.text2,
            outline = c.lineStrong,
            error = c.danger,
            scrim = c.scrim
        )
    } else {
        lightColorScheme(
            primary = c.accent,
            onPrimary = c.onAccent,
            primaryContainer = c.accentSoft,
            onPrimaryContainer = c.accentInk,
            background = c.bg,
            onBackground = c.text,
            surface = c.surface,
            onSurface = c.text,
            surfaceVariant = c.surface2,
            onSurfaceVariant = c.text2,
            outline = c.lineStrong,
            error = c.danger,
            scrim = c.scrim
        )
    }
    CompositionLocalProvider(LocalDsColors provides c) {
        MaterialTheme(
            colorScheme = material,
            shapes = Shapes(
                extraSmall = RoundedCornerShape(8.dp),
                small = RoundedCornerShape(12.dp),
                medium = RoundedCornerShape(16.dp),
                large = RoundedCornerShape(20.dp),
                extraLarge = RoundedCornerShape(27.dp)
            ),
            content = content
        )
    }
}
