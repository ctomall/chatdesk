package com.ctomall.chatdesk

import androidx.compose.animation.core.SpringSpec
import androidx.compose.animation.core.spring
import androidx.compose.ui.unit.Dp

/**
 * One motion vocabulary for interactive components.
 *
 * Press is quick and firm; release is a little softer so the control settles instead of
 * snapping. Large moving surfaces use the gentle spring. Compose's animations follow the
 * Android animator duration scale, so turning animations off shortens these automatically.
 */
object DsMotion {
    const val TINT_MS = 110
    const val FOCUS_MS = 190
    const val TOGGLE_MS = 200
    const val SCREEN_FADE_MS = 180
    const val TOAST_ENTER_MS = 180
    const val TOAST_EXIT_MS = 150
    const val THEME_SWEEP_MS = 620
    const val THEME_SWEEP_CLEAR_MS = 760L
    const val TOAST_VISIBLE_MS = 2400L

    /** High stiffness for the "acknowledgement" part of a press. */
    val PressSpring: SpringSpec<Float> = spring(dampingRatio = 0.62f, stiffness = 1100f)

    /** Lower stiffness on release gives a small, controlled overshoot. */
    val ReleaseSpring: SpringSpec<Float> = spring(dampingRatio = 0.56f, stiffness = 480f)

    /** The switch thumb stretches during press and settles with a soft bounce. */
    val ThumbSpring: SpringSpec<Dp> = spring(dampingRatio = 0.60f, stiffness = 720f)

    /** Slow, calm spring for large surfaces (sheets, dialogs, screen fades). */
    val GentleSpring: SpringSpec<Float> = spring(dampingRatio = 0.78f, stiffness = 280f)
}
