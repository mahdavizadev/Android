package com.studytracker.residency.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.studytracker.residency.R
import com.studytracker.residency.domain.ThemeMode
import com.studytracker.residency.ui.theme.AppDimens
import com.studytracker.residency.ui.theme.LocalAppColors
import com.studytracker.residency.ui.theme.appTween

enum class StatusKind { Ok, Info, Warning, Error }

/**
 * One-line status message. When [details] is not empty a "Details" toggle expands the list.
 */
@Composable
fun StatusBanner(
    summary: String,
    modifier: Modifier = Modifier,
    details: List<String> = emptyList(),
    kind: StatusKind = StatusKind.Warning,
    initiallyExpanded: Boolean = false
) {
    val colors = LocalAppColors.current
    val accent = when (kind) {
        StatusKind.Ok -> colors.ok
        StatusKind.Info -> colors.muted
        StatusKind.Warning -> colors.groupB
        StatusKind.Error -> colors.bad
    }
    val background = when (kind) {
        StatusKind.Warning -> colors.highlight
        StatusKind.Info -> colors.surfaceAlt
        else -> accent.copy(alpha = if (colors.isDark) 0.18f else 0.10f)
    }
    var expanded by rememberSaveable { mutableStateOf(initiallyExpanded) }
    val hasDetails = details.isNotEmpty()
    val toggleLabel = stringResource(if (expanded) R.string.label_hide else R.string.label_details)

    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(16.dp),
        color = background,
        contentColor = colors.text,
        border = BorderStroke(1.dp, accent.copy(alpha = 0.35f))
    ) {
        Column {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = AppDimens.MinTouch)
                    .then(
                        if (hasDetails) {
                            Modifier.clickable(
                                role = Role.Button,
                                onClickLabel = toggleLabel
                            ) { expanded = !expanded }
                        } else Modifier
                    )
                    .padding(horizontal = 14.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(8.dp)
                        .clip(CircleShape)
                        .background(accent)
                )
                Text(
                    text = summary,
                    modifier = Modifier.weight(1f),
                    style = MaterialTheme.typography.bodyMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (hasDetails) {
                    Text(
                        text = toggleLabel,
                        style = MaterialTheme.typography.labelMedium,
                        color = colors.muted
                    )
                    Icon(
                        painter = painterResource(
                            if (expanded) R.drawable.ic_expand_less else R.drawable.ic_expand_more
                        ),
                        contentDescription = null,
                        tint = colors.muted
                    )
                }
            }
            AnimatedVisibility(
                visible = expanded && hasDetails,
                enter = expandVertically(appTween()) + fadeIn(appTween()),
                exit = shrinkVertically(appTween()) + fadeOut(appTween())
            ) {
                Column(
                    modifier = Modifier.padding(start = 32.dp, end = 14.dp, bottom = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    details.forEach { line ->
                        Text(
                            text = "\u2022  $line",
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.text
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun StatusBannerSample() {
    StatusBanner(summary = "Plan is consistent", kind = StatusKind.Ok, modifier = Modifier.fillMaxWidth())
    StatusBanner(
        summary = "2 warnings in the plan",
        details = listOf("Group A total differs from subject pages", "Unknown subject: Mystery book"),
        kind = StatusKind.Warning,
        initiallyExpanded = true,
        modifier = Modifier.fillMaxWidth()
    )
    StatusBanner(summary = "Exam date is not inside any round", kind = StatusKind.Error, modifier = Modifier.fillMaxWidth())
}

@Preview(name = "StatusBanner light")
@Composable
private fun StatusBannerPreviewLight() = PreviewBox(ThemeMode.LIGHT) { StatusBannerSample() }

@Preview(name = "StatusBanner dark")
@Composable
private fun StatusBannerPreviewDark() = PreviewBox(ThemeMode.DARK) { StatusBannerSample() }
