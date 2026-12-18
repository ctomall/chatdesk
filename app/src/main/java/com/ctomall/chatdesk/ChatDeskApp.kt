package com.ctomall.chatdesk

import android.app.Activity
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat
import kotlinx.coroutines.delay

@Composable
fun ChatDeskApp(
    store: ChatDeskStore,
    updateController: UpdateController,
    onExit: () -> Unit
) {
    val themeSetting = store.data.settings.theme
    val systemDark = isSystemInDarkTheme()
    val dark = when (themeSetting) {
        "dark" -> true
        "light" -> false
        else -> systemDark
    }
    ChatDeskTheme(darkTheme = dark) {
        val c = dsColors
        val view = LocalView.current
        val activity = LocalContext.current as? Activity
        SideEffect {
            val window = activity?.window ?: return@SideEffect
            window.statusBarColor = c.bg.toArgb()
            window.navigationBarColor = c.navBg.toArgb()
            WindowCompat.getInsetsController(window, view).apply {
                isAppearanceLightStatusBars = !dark
                isAppearanceLightNavigationBars = !dark
            }
        }
        BackHandler {
            if (!store.handleBack()) onExit()
        }
        LaunchedEffect(Unit) {
            if (updateController.state.state == "idle" && !updateController.hasChecked) {
                updateController.hasChecked = true
                updateController.check(false)
            }
        }
        store.toast?.let { t ->
            LaunchedEffect(t.id) {
                delay(DsMotion.TOAST_VISIBLE_MS)
                store.dismissToast(t.id)
            }
        }
        store.themeSweep?.let { s ->
            LaunchedEffect(s.id) {
                delay(DsMotion.THEME_SWEEP_CLEAR_MS)
                store.clearThemeSweep(s.id)
            }
        }
        Surface(modifier = Modifier.fillMaxSize(), color = c.bg) {
            Box(Modifier.fillMaxSize().background(c.bg)) {
                Crossfade(
                    targetState = store.screen,
                    animationSpec = tween(DsMotion.SCREEN_FADE_MS),
                    label = "screenFade"
                ) { screen ->
                    when (screen) {
                        is Screen.Tab -> TabRoot(store, screen.tab, updateController)
                        is Screen.ChatDetail -> ChatDetailScreen(store, screen.id)
                        is Screen.Contact -> ContactScreen(store, screen.id)
                        is Screen.SettingsDetail -> SettingsDetailScreen(store, screen.key)
                        is Screen.Feature -> FeatureScreen(store, screen.key)
                        Screen.Settings -> SettingsScreen(store, updateController)
                        Screen.Update -> UpdateScreen(store, updateController)
                        Screen.About -> AboutScreen(store)
                        Screen.Link -> WuppLinkScreen(store)
                        Screen.WuppChats -> WuppChatsScreen(store)
                        is Screen.WuppChatDetail -> WuppChatDetailScreen(store, screen.jid)
                        Screen.WuppContacts -> WuppContactsScreen(store)
                        is Screen.WuppContactDetail -> WuppContactDetailScreen(store, screen.jid)
                        Screen.WuppGroups -> WuppGroupsScreen(store)
                        is Screen.WuppGroupDetail -> WuppGroupDetailScreen(store, screen.jid)
                        Screen.WuppStatuses -> WuppStatusesScreen(store)
                        is Screen.WuppStatusView -> WuppStatusViewerScreen(store, screen.id)
                        Screen.WuppPrivacy -> WuppPrivacyScreen(store)
                        Screen.WuppStatusCompose -> WuppStatusComposeScreen(store)
                        Screen.WuppGlobalSearch -> WuppGlobalSearchScreen(store)
                        Screen.WuppBackup -> WuppBackupScreen(store)
                    }
                }
                ThemeSweepLayer(store)
                MenuLayer(store)
                SheetLayer(store, updateController)
                DialogLayer(store)
                store.storyIndex?.let { StoryViewer(store) }
                store.call?.let { CallOverlay(store) }
                ToastLayer(store)
            }
        }
    }
}

@Composable
private fun ThemeSweepLayer(store: ChatDeskStore) {
    val sweep = store.themeSweep ?: return
    val c = dsColors
    Box(
        modifier = Modifier
            .fillMaxSize()
            .themeSweep(sweep, c.accentSoft)
    )
}

@Composable
private fun Modifier.themeSweep(sweep: ThemeSweep, color: Color): Modifier {
    val progress = remember(sweep.id) { Animatable(0f) }
    LaunchedEffect(sweep.id) {
        progress.animateTo(1f, animationSpec = tween(DsMotion.THEME_SWEEP_MS, easing = LinearOutSlowInEasing))
    }
    return this.drawWithContent {
        drawContent()
        val cx = if (sweep.x < 0f) size.width / 2f else sweep.x
        val cy = if (sweep.y < 0f) size.height / 2f else sweep.y
        val radius = maxOf(size.width, size.height) * (0.12f + progress.value * 0.95f)
        drawCircle(color = color.copy(alpha = (1f - progress.value) * 0.9f), radius = radius, center = Offset(cx, cy))
    }
}
