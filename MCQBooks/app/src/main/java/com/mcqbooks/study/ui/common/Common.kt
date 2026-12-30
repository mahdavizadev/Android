package com.mcqbooks.study.ui.common

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.animateIntAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.ui.unit.sp
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.mcqbooks.study.R
import com.mcqbooks.study.ui.theme.status

@Composable
fun KeepScreenOn() {
    val view = LocalView.current
    DisposableEffect(view) {
        view.keepScreenOn = true
        onDispose { view.keepScreenOn = false }
    }
}

@Composable
fun BackButton(onClick: () -> Unit) {
    IconButton(onClick = onClick) {
        Icon(painterResource(R.drawable.ic_back), contentDescription = stringResource(R.string.back))
    }
}

/** A label with a switch; the whole row is the touch target. */
@Composable
fun SwitchRow(label: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .toggleable(value = checked, role = Role.Switch, onValueChange = onChange),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(label, modifier = Modifier.weight(1f))
        Switch(checked = checked, onCheckedChange = null, modifier = Modifier.padding(vertical = 8.dp))
    }
}

enum class PillTone { Neutral, Success, Warning, Danger }

/** A small rounded label with an icon and text. Status is never shown by colour alone. */
@Composable
fun StatusPill(text: String, icon: Int, tone: PillTone, modifier: Modifier = Modifier) {
    val status = MaterialTheme.status
    val scheme = MaterialTheme.colorScheme
    val container = when (tone) {
        PillTone.Neutral -> scheme.surfaceContainerHighest
        PillTone.Success -> status.successContainer
        PillTone.Warning -> status.warningContainer
        PillTone.Danger -> status.dangerContainer
    }
    val content = when (tone) {
        PillTone.Neutral -> scheme.onSurfaceVariant
        PillTone.Success -> status.onSuccessContainer
        PillTone.Warning -> status.onWarningContainer
        PillTone.Danger -> status.onDangerContainer
    }
    Surface(modifier = modifier, shape = CircleShape, color = container, contentColor = content) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Icon(painterResource(icon), contentDescription = null, modifier = Modifier.size(16.dp))
            Text(text, style = MaterialTheme.typography.labelLarge)
        }
    }
}

/** A rounded progress bar whose fill springs to its new value. */
@Composable
fun SoftProgress(fraction: Float, modifier: Modifier = Modifier) {
    val animated by animateFloatAsState(
        targetValue = fraction.coerceIn(0f, 1f),
        animationSpec = spring<Float>(stiffness = Spring.StiffnessMediumLow),
        label = "progress",
    )
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(8.dp)
            .clip(CircleShape)
            .background(MaterialTheme.colorScheme.surfaceContainerHighest),
    ) {
        Box(
            Modifier
                .fillMaxHeight()
                .fillMaxWidth(animated)
                .background(MaterialTheme.colorScheme.primary),
        )
    }
}

/** A number that counts up or down to [target]. */
@Composable
fun rememberAnimatedInt(target: Int): Int {
    val value by animateIntAsState(
        targetValue = target,
        animationSpec = spring<Int>(stiffness = Spring.StiffnessLow),
        label = "count",
    )
    return value
}

/** A light haptic tick that does nothing when haptics are switched off. */
@Composable
fun rememberTick(enabled: Boolean): () -> Unit {
    val haptic = LocalHapticFeedback.current
    return remember(haptic, enabled) {
        val tick: () -> Unit = {
            if (enabled) haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        }
        tick
    }
}

/**
 * One action of a top or bottom bar, the same in MCQ and Facts: an icon (or a short glyph such
 * as "70") over a short label, with a tap area of at least 44 x 48 dp.
 */
@Composable
fun BarAction(
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    icon: Int? = null,
    glyph: String = "",
    enabled: Boolean = true,
    selected: Boolean = false,
    description: String? = null,
    minWidth: Dp = 44.dp,
) {
    val scheme = MaterialTheme.colorScheme
    val color = when {
        !enabled -> scheme.onSurface.copy(alpha = 0.38f)
        selected -> scheme.primary
        else -> scheme.onSurfaceVariant
    }
    Column(
        modifier = modifier
            .widthIn(min = minWidth)
            .heightIn(min = 48.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(if (selected) scheme.primaryContainer.copy(alpha = 0.6f) else scheme.surface.copy(alpha = 0f))
            .clickable(enabled = enabled, role = Role.Button, onClickLabel = description, onClick = onClick)
            .padding(horizontal = 2.dp, vertical = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        if (icon != null) Icon(painterResource(icon), contentDescription = description, tint = color, modifier = Modifier.size(22.dp))
        else Text(glyph, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = color, maxLines = 1)
        Text(label, style = com.mcqbooks.study.ui.theme.McqType.small, color = color, maxLines = 1, softWrap = false)
    }
}

/** The bottom bar of the study screen and of a Facts chapter. It takes its own space, so it covers nothing. */
@Composable
fun BottomActionBar(content: @Composable RowScope.() -> Unit) {
    Surface(color = MaterialTheme.colorScheme.surfaceContainer, modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.navigationBarsPadding().padding(horizontal = 8.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
            content = content,
        )
    }
}
