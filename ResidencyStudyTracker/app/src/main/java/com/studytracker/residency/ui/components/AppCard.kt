package com.studytracker.residency.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.studytracker.residency.domain.ThemeMode
import com.studytracker.residency.ui.theme.AppDimens
import com.studytracker.residency.ui.theme.AppText
import com.studytracker.residency.ui.theme.LocalAppColors

/**
 * The basic card: 20dp corners, 1dp outline, no shadow, 16dp padding.
 * Children are spaced 8dp apart by default. Pass [onClick] to make the whole card tappable.
 */
@Composable
fun AppCard(
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
    containerColor: Color = Color.Unspecified,
    contentPadding: PaddingValues = PaddingValues(AppDimens.CardPadding),
    verticalArrangement: Arrangement.Vertical = Arrangement.spacedBy(AppDimens.Space),
    content: @Composable ColumnScope.() -> Unit
) {
    val colors = LocalAppColors.current
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(AppDimens.CardRadius),
        color = if (containerColor == Color.Unspecified) colors.surface else containerColor,
        contentColor = colors.text,
        tonalElevation = 0.dp,
        shadowElevation = 0.dp,
        border = BorderStroke(1.dp, colors.outline)
    ) {
        val clickModifier =
            if (onClick != null) Modifier.clickable(role = Role.Button, onClick = onClick) else Modifier
        Column(
            modifier = clickModifier.padding(contentPadding),
            verticalArrangement = verticalArrangement,
            content = content
        )
    }
}

@Composable
private fun AppCardSample() {
    AppCard(Modifier.fillMaxWidth()) {
        Text("Card title")
        Text(
            "Muted caption text",
            style = AppText.caption.copy(color = LocalAppColors.current.muted)
        )
    }
}

@Preview(name = "AppCard light")
@Composable
private fun AppCardPreviewLight() = PreviewBox(ThemeMode.LIGHT) { AppCardSample() }

@Preview(name = "AppCard dark")
@Composable
private fun AppCardPreviewDark() = PreviewBox(ThemeMode.DARK) { AppCardSample() }
