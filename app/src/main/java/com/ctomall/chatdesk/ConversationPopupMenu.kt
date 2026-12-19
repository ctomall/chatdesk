package com.ctomall.chatdesk

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupProperties

/** Anchored original-style menu without an animation-driven measurement cycle. */
@Composable
internal fun ConversationPopupMenu(expanded: Boolean, onDismissRequest: () -> Unit, content: @Composable ColumnScope.() -> Unit) {
    if (!expanded) return
    val c = dsColors
    Popup(alignment = Alignment.TopEnd, offset = IntOffset(0, 40), onDismissRequest = onDismissRequest,
        properties = PopupProperties(focusable = true)) {
        Column(Modifier.width(224.dp).heightIn(max = 400.dp).shadow(8.dp, RoundedCornerShape(20.dp))
            .clip(RoundedCornerShape(20.dp)).background(c.surfaceElev).verticalScroll(rememberScrollState()).padding(vertical = 6.dp), content = content)
    }
}
