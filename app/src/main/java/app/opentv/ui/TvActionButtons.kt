/*
 * This file is part of OpenTV.
 * Copyright (C) 2026 The OpenTV Contributors
 * Licensed under the GNU General Public License v3.0 or later.
 */
package app.opentv.ui

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonColors
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.scale
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

/** Filled button with a high-contrast TV D-pad focus ring and subtle scale. */
@Composable
fun TvPrimaryButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    colors: ButtonColors = ButtonDefaults.buttonColors(),
    content: @Composable RowScope.() -> Unit,
) {
    var focused by remember { mutableStateOf(false) }
    val scale by animateFloatAsState(if (focused) 1.06f else 1f, label = "tvPrimaryBtnScale")
    Button(
        onClick = onClick,
        enabled = enabled,
        shape = RoundedCornerShape(percent = 50),
        colors = colors,
        border = if (focused) BorderStroke(3.dp, Color.White) else null,
        elevation = ButtonDefaults.buttonElevation(
            defaultElevation = 0.dp,
            focusedElevation = 8.dp,
        ),
        modifier = modifier
            .scale(scale)
            .onFocusChanged { focused = it.isFocused },
        content = content,
    )
}

/** Outlined button with a bright TV D-pad focus fill, border, and subtle scale. */
@Composable
fun TvOutlinedButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    contentColor: Color = MaterialTheme.colorScheme.onSurface,
    focusedContainerColor: Color = MaterialTheme.colorScheme.primary.copy(alpha = 0.24f),
    focusedBorderColor: Color = Color.White,
    content: @Composable RowScope.() -> Unit,
) {
    var focused by remember { mutableStateOf(false) }
    val scale by animateFloatAsState(if (focused) 1.06f else 1f, label = "tvOutlinedBtnScale")
    OutlinedButton(
        onClick = onClick,
        enabled = enabled,
        shape = RoundedCornerShape(percent = 50),
        colors = ButtonDefaults.outlinedButtonColors(
            containerColor = if (focused) focusedContainerColor else Color.Transparent,
            contentColor = if (focused) Color.White else contentColor,
        ),
        border = BorderStroke(
            width = if (focused) 3.dp else 1.dp,
            color = if (focused) focusedBorderColor else MaterialTheme.colorScheme.outline,
        ),
        modifier = modifier
            .scale(scale)
            .onFocusChanged { focused = it.isFocused },
        content = content,
    )
}

/** Text button with a clear TV D-pad focus background, border, and subtle scale. */
@Composable
fun TvTextButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    contentColor: Color = MaterialTheme.colorScheme.primary,
    content: @Composable RowScope.() -> Unit,
) {
    var focused by remember { mutableStateOf(false) }
    val scale by animateFloatAsState(if (focused) 1.06f else 1f, label = "tvTextBtnScale")
    TextButton(
        onClick = onClick,
        enabled = enabled,
        shape = RoundedCornerShape(percent = 50),
        colors = ButtonDefaults.textButtonColors(
            containerColor = if (focused) MaterialTheme.colorScheme.primary.copy(alpha = 0.26f) else Color.Transparent,
            contentColor = if (focused) Color.White else contentColor,
        ),
        border = if (focused) BorderStroke(2.5.dp, Color.White) else null,
        modifier = modifier
            .scale(scale)
            .onFocusChanged { focused = it.isFocused },
        content = content,
    )
}
