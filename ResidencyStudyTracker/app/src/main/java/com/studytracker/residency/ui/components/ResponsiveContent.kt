package com.studytracker.residency.ui.components

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.Preview
import com.studytracker.residency.domain.ThemeMode
import com.studytracker.residency.ui.theme.AppDimens

/**
 * Limits content to 640dp and centres it on wide screens (tablets, landscape).
 * Fills the available space; children are laid out in a Column, so a LazyColumn can use
 * `Modifier.weight(1f)` below an [AppTopBar]. Every screen uses this wrapper.
 */
@Composable
fun ResponsiveContent(
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit
) {
    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter
    ) {
        Column(
            modifier = Modifier
                .widthIn(max = AppDimens.MaxContentWidth)
                .fillMaxWidth()
                .fillMaxHeight(),
            content = content
        )
    }
}

@Composable
private fun ResponsiveContentSample() {
    ResponsiveContent(modifier = Modifier.fillMaxWidth()) {
        Text("Content is at most 640dp wide and centred")
    }
}

@Preview(name = "ResponsiveContent light", widthDp = 900, heightDp = 200)
@Composable
private fun ResponsiveContentPreviewLight() = PreviewBox(ThemeMode.LIGHT) { ResponsiveContentSample() }

@Preview(name = "ResponsiveContent dark", widthDp = 900, heightDp = 200)
@Composable
private fun ResponsiveContentPreviewDark() = PreviewBox(ThemeMode.DARK) { ResponsiveContentSample() }
