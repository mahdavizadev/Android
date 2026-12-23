package com.mcqbooks.study.ui.common

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.animateIntAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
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
