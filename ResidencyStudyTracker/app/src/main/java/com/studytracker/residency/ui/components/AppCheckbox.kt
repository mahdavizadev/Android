package com.studytracker.residency.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.studytracker.residency.domain.GroupId
import com.studytracker.residency.domain.ThemeMode
import com.studytracker.residency.ui.theme.LocalAppColors
import com.studytracker.residency.ui.theme.groupColor

/** Returns a function that plays a light haptic tick. */
@Composable
fun rememberLightHaptic(): () -> Unit {
    val haptic = LocalHapticFeedback.current
    return remember(haptic) {
        { haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove) }
    }
}

/** Material checkbox (48dp tap target) with a light haptic tick on every change. */
@Composable
fun AppCheckbox(
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    accent: Color = Color.Unspecified,
    contentDescription: String? = null
) {
    val colors = LocalAppColors.current
    val tick = rememberLightHaptic()
    val description = contentDescription
    Checkbox(
        checked = checked,
        onCheckedChange = {
            tick()
            onCheckedChange(it)
        },
        modifier = modifier.then(
            if (description != null) {
                Modifier.semantics { this.contentDescription = description }
            } else Modifier
        ),
        enabled = enabled,
        colors = CheckboxDefaults.colors(
            checkedColor = if (accent == Color.Unspecified) colors.text else accent,
            uncheckedColor = colors.muted,
            checkmarkColor = colors.surface
        )
    )
}

@Composable
private fun AppCheckboxSample() {
    var a by remember { mutableStateOf(true) }
    var b by remember { mutableStateOf(false) }
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        AppCheckbox(checked = a, onCheckedChange = { a = it }, accent = groupColor(GroupId.A), contentDescription = "Done")
        Text("Exam 1")
        AppCheckbox(checked = b, onCheckedChange = { b = it }, contentDescription = "Not done")
        Text("Exam 2")
    }
}

@Preview(name = "AppCheckbox light")
@Composable
private fun AppCheckboxPreviewLight() = PreviewBox(ThemeMode.LIGHT) { AppCheckboxSample() }

@Preview(name = "AppCheckbox dark")
@Composable
private fun AppCheckboxPreviewDark() = PreviewBox(ThemeMode.DARK) { AppCheckboxSample() }
