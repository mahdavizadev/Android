package com.studytracker.residency.ui.components

import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.studytracker.residency.domain.ThemeMode
import com.studytracker.residency.ui.theme.LocalAppColors

/** A section title with an optional trailing action slot (give actions a 48dp tap target). */
@Composable
fun SectionHeader(
    title: String,
    modifier: Modifier = Modifier,
    trailing: (@Composable () -> Unit)? = null
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 32.dp)
            .padding(top = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = title,
            modifier = Modifier
                .weight(1f)
                .semantics { heading() },
            style = MaterialTheme.typography.titleSmall,
            color = LocalAppColors.current.muted,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        if (trailing != null) trailing()
    }
}

@Composable
private fun SectionHeaderSample() {
    SectionHeader(title = "This week")
    SectionHeader(title = "Rounds", trailing = { Text("Edit") })
}

@Preview(name = "SectionHeader light")
@Composable
private fun SectionHeaderPreviewLight() = PreviewBox(ThemeMode.LIGHT) { SectionHeaderSample() }

@Preview(name = "SectionHeader dark")
@Composable
private fun SectionHeaderPreviewDark() = PreviewBox(ThemeMode.DARK) { SectionHeaderSample() }
