package com.studytracker.residency.ui.components

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.studytracker.residency.R
import com.studytracker.residency.domain.ThemeMode
import com.studytracker.residency.ui.theme.AppText
import com.studytracker.residency.ui.theme.LocalAppColors

/**
 * Screen header: a one-line [title] (for example "Sat 13 Azar 1405 - Day 5"), an optional
 * muted [subtitle], extra [actions] and a settings icon when [onOpenSettings] is not null.
 * Pass [onBack] to show a back arrow (Settings, Import). Handles the status bar inset itself.
 */
@Composable
fun AppTopBar(
    title: String,
    onOpenSettings: (() -> Unit)?,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    onBack: (() -> Unit)? = null,
    actions: @Composable RowScope.() -> Unit = {}
) {
    val colors = LocalAppColors.current
    Row(
        modifier = modifier
            .fillMaxWidth()
            .statusBarsPadding()
            .heightIn(min = 64.dp)
            .padding(start = if (onBack == null) 16.dp else 4.dp, end = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (onBack != null) {
            IconButton(onClick = onBack) {
                Icon(
                    painter = painterResource(R.drawable.ic_arrow_back),
                    contentDescription = stringResource(R.string.cd_back),
                    tint = colors.text
                )
            }
        }
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                color = colors.text,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            if (subtitle != null) {
                Text(
                    text = subtitle,
                    style = AppText.caption.copy(color = colors.muted),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
        actions()
        if (onOpenSettings != null) {
            IconButton(onClick = onOpenSettings) {
                Icon(
                    painter = painterResource(R.drawable.ic_settings),
                    contentDescription = stringResource(R.string.cd_settings),
                    tint = colors.text
                )
            }
        }
    }
}

@Composable
private fun AppTopBarSample() {
    AppTopBar(
        title = "Sat 13 Azar 1405 \u00B7 Day 5",
        subtitle = "Round 1 \u00B7 Group A",
        onOpenSettings = {},
        modifier = Modifier.fillMaxWidth()
    )
    AppTopBar(title = "Settings", onOpenSettings = null, onBack = {})
}

@Preview(name = "AppTopBar light")
@Composable
private fun AppTopBarPreviewLight() = PreviewBox(ThemeMode.LIGHT) { AppTopBarSample() }

@Preview(name = "AppTopBar dark")
@Composable
private fun AppTopBarPreviewDark() = PreviewBox(ThemeMode.DARK) { AppTopBarSample() }
