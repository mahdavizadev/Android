package com.studytracker.residency.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.studytracker.residency.domain.ThemeMode
import com.studytracker.residency.ui.theme.LocalAppColors
import com.studytracker.residency.ui.theme.ResidencyTheme

/** Wraps a @Preview in the app theme (light or dark) on the app background. */
@Composable
internal fun PreviewBox(mode: ThemeMode, content: @Composable ColumnScope.() -> Unit) {
    ResidencyTheme(themeMode = mode) {
        Surface(color = LocalAppColors.current.background) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                content = content
            )
        }
    }
}
