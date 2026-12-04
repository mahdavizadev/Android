package com.studytracker.residency.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.studytracker.residency.domain.GroupId
import com.studytracker.residency.domain.ThemeMode
import com.studytracker.residency.ui.theme.LocalAppColors
import com.studytracker.residency.ui.theme.groupColor

/** A small coloured dot in the accent colour of [group]. */
@Composable
fun GroupDot(
    group: GroupId,
    modifier: Modifier = Modifier,
    size: Dp = 10.dp
) {
    Box(
        modifier = modifier
            .size(size)
            .clip(CircleShape)
            .background(groupColor(group))
    )
}

/** A pill with the group dot and a label such as "Group A". */
@Composable
fun GroupBadge(
    group: GroupId,
    modifier: Modifier = Modifier,
    label: String = "Group ${group.name}"
) {
    val colors = LocalAppColors.current
    Row(
        modifier = modifier
            .clip(CircleShape)
            .background(colors.groupTint(group))
            .padding(horizontal = 10.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        GroupDot(group = group, size = 8.dp)
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = colors.text,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun GroupBadgeSample() {
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        GroupBadge(GroupId.A)
        GroupBadge(GroupId.B)
        GroupBadge(GroupId.C)
    }
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        GroupDot(GroupId.A)
        GroupDot(GroupId.B)
        GroupDot(GroupId.C)
    }
}

@Preview(name = "GroupBadge light")
@Composable
private fun GroupBadgePreviewLight() = PreviewBox(ThemeMode.LIGHT) { GroupBadgeSample() }

@Preview(name = "GroupBadge dark")
@Composable
private fun GroupBadgePreviewDark() = PreviewBox(ThemeMode.DARK) { GroupBadgeSample() }
