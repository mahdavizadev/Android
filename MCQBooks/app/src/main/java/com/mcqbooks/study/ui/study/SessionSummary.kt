package com.mcqbooks.study.ui.study

import androidx.compose.ui.res.stringResource
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextAlign
import com.mcqbooks.study.R
import com.mcqbooks.study.ui.common.McqButton
import com.mcqbooks.study.ui.common.McqIcon
import com.mcqbooks.study.ui.common.McqOutlinedButton
import com.mcqbooks.study.ui.common.McqTextButton
import com.mcqbooks.study.ui.theme.Dimens
import com.mcqbooks.study.ui.theme.status

/**
 * Shown at the end of a chapter or session instead of closing the screen. A null action is not
 * offered. The system Back button returns to the last question.
 */
@Composable
fun SessionSummary(
    title: String,
    right: Int,
    wrong: Int,
    guessed: Int,
    notMarked: Int,
    onPractise: (() -> Unit)?,
    onNextChapter: (() -> Unit)?,
    onDone: () -> Unit,
    onReturn: () -> Unit,
) {
    BackHandler(onBack = onReturn)
    Column(
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .navigationBarsPadding()
            .verticalScroll(rememberScrollState())
            .padding(Dimens.lg),
        verticalArrangement = Arrangement.spacedBy(Dimens.sm),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(title, style = MaterialTheme.typography.headlineSmall, textAlign = TextAlign.Center)
        Text(
            stringResource(R.string.v_today_s_results),
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        CountRow("Right", right, R.drawable.ic_check, MaterialTheme.status.success)
        CountRow("Wrong", wrong, R.drawable.ic_close, MaterialTheme.colorScheme.error)
        CountRow("Guessed", guessed, null, MaterialTheme.colorScheme.onSurface)
        if (notMarked > 0) CountRow("Not marked", notMarked, null, MaterialTheme.colorScheme.onSurfaceVariant)

        val full = Modifier.fillMaxWidth()
        if (onNextChapter != null) {
            McqButton(onClick = onNextChapter, modifier = full.padding(top = Dimens.md)) { Text(stringResource(R.string.t_next_chapter)) }
        }
        if (onPractise != null) {
            McqOutlinedButton(onClick = onPractise, modifier = full) { Text(stringResource(R.string.v_practise_wrong_ones, (wrong).toString())) }
        }
        if (onNextChapter == null) {
            McqButton(onClick = onDone, modifier = full.padding(top = Dimens.md)) { Text(stringResource(R.string.t_done)) }
        } else {
            McqTextButton(onClick = onDone, modifier = full) { Text(stringResource(R.string.t_done)) }
        }
    }
}

@Composable
private fun CountRow(label: String, count: Int, icon: Int?, color: Color) {
    Column(Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(vertical = Dimens.sm),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(Dimens.sm),
        ) {
            if (icon != null) McqIcon(icon, null, tint = color)
            Text(label, Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
            Text(count.toString(), style = MaterialTheme.typography.titleLarge, color = color)
        }
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
    }
}
