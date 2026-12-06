package com.studytracker.residency.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.studytracker.residency.domain.GroupId
import com.studytracker.residency.domain.ThemeMode
import com.studytracker.residency.ui.theme.AppText
import com.studytracker.residency.ui.theme.LocalAppColors
import com.studytracker.residency.ui.theme.groupColor

/** A compact figure with a muted label under it. [accent] colours the figure. */
@Composable
fun StatChip(
    label: String,
    value: String,
    modifier: Modifier = Modifier,
    accent: Color = Color.Unspecified
) {
    val colors = LocalAppColors.current
    Surface(
        modifier = modifier.semantics(mergeDescendants = true) { },
        shape = RoundedCornerShape(16.dp),
        color = colors.surfaceAlt,
        contentColor = colors.text
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(
                text = value,
                style = AppText.statValue.copy(
                    color = if (accent == Color.Unspecified) colors.text else accent
                ),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = label,
                style = AppText.caption.copy(color = colors.muted),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun StatChipSample() {
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        StatChip(label = "pages left", value = "516", accent = groupColor(GroupId.A))
        StatChip(label = "days left", value = "2")
        StatChip(label = "vs target", value = "-27", accent = LocalAppColors.current.bad)
    }
}

@Preview(name = "StatChip light")
@Composable
private fun StatChipPreviewLight() = PreviewBox(ThemeMode.LIGHT) { StatChipSample() }

@Preview(name = "StatChip dark")
@Composable
private fun StatChipPreviewDark() = PreviewBox(ThemeMode.DARK) { StatChipSample() }
