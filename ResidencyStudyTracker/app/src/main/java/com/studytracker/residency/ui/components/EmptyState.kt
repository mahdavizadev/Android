package com.studytracker.residency.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.studytracker.residency.domain.ThemeMode
import com.studytracker.residency.ui.theme.LocalAppColors

/** Centred "nothing here yet" block with an optional message and action. */
@Composable
fun EmptyState(
    title: String,
    modifier: Modifier = Modifier,
    message: String? = null,
    action: (@Composable () -> Unit)? = null
) {
    val colors = LocalAppColors.current
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 32.dp, vertical = 40.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleMedium,
            color = colors.text,
            textAlign = TextAlign.Center
        )
        if (message != null) {
            Text(
                text = message,
                style = MaterialTheme.typography.bodyMedium,
                color = colors.muted,
                textAlign = TextAlign.Center
            )
        }
        if (action != null) action()
    }
}

@Composable
private fun EmptyStateSample() {
    EmptyState(
        title = "No days logged yet",
        message = "Log what you read today and it will show up here.",
        action = { Button(onClick = {}) { Text("Add today") } }
    )
}

@Preview(name = "EmptyState light")
@Composable
private fun EmptyStatePreviewLight() = PreviewBox(ThemeMode.LIGHT) { EmptyStateSample() }

@Preview(name = "EmptyState dark")
@Composable
private fun EmptyStatePreviewDark() = PreviewBox(ThemeMode.DARK) { EmptyStateSample() }
