package com.studytracker.residency.ui.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.size
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.studytracker.residency.domain.JDate
import com.studytracker.residency.domain.Jalali
import com.studytracker.residency.ui.theme.AppDimens
import com.studytracker.residency.ui.theme.AppText
import com.studytracker.residency.ui.theme.LocalAppColors
import java.time.LocalDate

private const val MIN_YEAR = 1300
private const val MAX_YEAR = 1500

@Composable
fun JalaliDatePickerDialog(
    initial: LocalDate,
    onDismiss: () -> Unit,
    onConfirm: (LocalDate) -> Unit
) {
    val start = remember(initial) { Jalali.toJalali(initial) }
    var y by remember(initial) { mutableIntStateOf(start.y.coerceIn(MIN_YEAR, MAX_YEAR)) }
    var m by remember(initial) { mutableIntStateOf(start.m) }
    var d by remember(initial) { mutableIntStateOf(start.d) }
    val len = Jalali.monthLength(y, m)
    val day = d.coerceIn(1, len)
    val greg = Jalali.toGregorian(JDate(y, m, day))

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Choose a date") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(AppDimens.Space)) {
                Stepper(
                    label = "Year", value = y.toString(),
                    onMinus = { if (y > MIN_YEAR) y-- }, onPlus = { if (y < MAX_YEAR) y++ },
                    minusDescription = "Previous year", plusDescription = "Next year"
                )
                Stepper(
                    label = "Month", value = Jalali.monthName(m),
                    onMinus = { m = if (m == 1) 12 else m - 1 }, onPlus = { m = if (m == 12) 1 else m + 1 },
                    minusDescription = "Previous month", plusDescription = "Next month"
                )
                Stepper(
                    label = "Day", value = day.toString(),
                    onMinus = { d = if (day == 1) len else day - 1 }, onPlus = { d = if (day >= len) 1 else day + 1 },
                    minusDescription = "Previous day", plusDescription = "Next day"
                )
                Text(
                    "$day ${Jalali.monthName(m)} $y  (${greg})",
                    style = AppText.caption,
                    color = LocalAppColors.current.muted
                )
            }
        },
        confirmButton = {
            TextButton(
                onClick = { onConfirm(greg) },
                modifier = Modifier.heightIn(min = AppDimens.MinTouch)
            ) { Text("OK") }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                modifier = Modifier.heightIn(min = AppDimens.MinTouch)
            ) { Text("Cancel") }
        }
    )
}

@Composable
private fun Stepper(
    label: String,
    value: String,
    onMinus: () -> Unit,
    onPlus: () -> Unit,
    minusDescription: String,
    plusDescription: String
) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(label, style = AppText.caption, color = LocalAppColors.current.muted, modifier = Modifier.weight(0.7f))
        OutlinedButton(onClick = onMinus, modifier = Modifier.size(AppDimens.MinTouch), contentPadding = androidx.compose.foundation.layout.PaddingValues(0.dp)) {
            Text("\u2212", modifier = Modifier.semantics { contentDescription = minusDescription })
        }
        Text(
            value,
            style = MaterialTheme.typography.titleMedium,
            textAlign = TextAlign.Center,
            modifier = Modifier.weight(1.4f)
        )
        OutlinedButton(onClick = onPlus, modifier = Modifier.size(AppDimens.MinTouch), contentPadding = androidx.compose.foundation.layout.PaddingValues(0.dp)) {
            Text("+", modifier = Modifier.semantics { contentDescription = plusDescription })
        }
    }
}
