package com.studytracker.residency.ui.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.unit.dp
import com.studytracker.residency.domain.Jalali
import com.studytracker.residency.plantext.PlanTextUtil
import com.studytracker.residency.ui.components.AppCard
import com.studytracker.residency.ui.components.SectionHeader
import com.studytracker.residency.ui.theme.AppDimens
import com.studytracker.residency.ui.theme.AppText
import com.studytracker.residency.ui.theme.LocalAppColors
import java.time.LocalDate

internal fun parseInt(s: String): Int? = PlanTextUtil.normalize(s).trim().toIntOrNull()

internal fun parseDouble(s: String): Double? =
    PlanTextUtil.normalize(s).trim().replace(',', '.').toDoubleOrNull()

@Composable
internal fun SettingsCard(title: String, content: @Composable ColumnScope.() -> Unit) {
    AppCard {
        SectionHeader(title)
        content()
    }
}

@Composable
internal fun CommitField(
    label: String,
    current: String,
    modifier: Modifier = Modifier,
    keyboard: KeyboardType = KeyboardType.Number,
    onCommit: (String) -> Boolean
) {
    var text by remember(current) { mutableStateOf(current) }
    val focus = LocalFocusManager.current
    fun commit() {
        if (text != current && !onCommit(text)) text = current
    }
    OutlinedTextField(
        value = text,
        onValueChange = { text = it },
        modifier = modifier
            .heightIn(min = AppDimens.MinTouch)
            .onFocusChanged { if (!it.isFocused) commit() },
        label = { Text(label) },
        singleLine = true,
        textStyle = LocalTextStyle.current.copy(textDirection = TextDirection.Content),
        keyboardOptions = KeyboardOptions(keyboardType = keyboard, imeAction = ImeAction.Done),
        keyboardActions = KeyboardActions(onDone = {
            commit()
            focus.clearFocus()
        })
    )
}

@Composable
internal fun IntField(
    label: String,
    value: Int,
    post: (String) -> Unit,
    modifier: Modifier = Modifier,
    onValue: (Int) -> Unit
) {
    CommitField(label, value.toString(), modifier) { t ->
        val v = parseInt(t)
        if (v == null) {
            post("Enter a whole number for $label")
            false
        } else {
            onValue(v)
            true
        }
    }
}

@Composable
internal fun DoubleField(
    label: String,
    value: Double,
    post: (String) -> Unit,
    modifier: Modifier = Modifier,
    onValue: (Double) -> Unit
) {
    val shown = if (value == Math.floor(value)) value.toInt().toString() else value.toString()
    CommitField(label, shown, modifier, KeyboardType.Decimal) { t ->
        val v = parseDouble(t)
        if (v == null) {
            post("Enter a number for $label")
            false
        } else {
            onValue(v)
            true
        }
    }
}

@Composable
internal fun DateRow(label: String, date: LocalDate, onPick: (LocalDate) -> Unit, modifier: Modifier = Modifier) {
    var show by remember { mutableStateOf(false) }
    val text = Jalali.format(date)
    Row(modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(label, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
        OutlinedButton(
            onClick = { show = true },
            modifier = Modifier
                .heightIn(min = AppDimens.MinTouch)
                .semantics { contentDescription = "$label: $text. Change date" }
        ) { Text(text) }
    }
    if (show) {
        JalaliDatePickerDialog(
            initial = date,
            onDismiss = { show = false },
            onConfirm = {
                show = false
                onPick(it)
            }
        )
    }
}

@Composable
internal fun SelectRow(selected: Boolean, label: String, onClick: () -> Unit, description: String? = null) {
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = AppDimens.MinTouch)
            .selectable(selected = selected, onClick = onClick, role = Role.RadioButton),
        verticalAlignment = Alignment.CenterVertically
    ) {
        RadioButton(selected = selected, onClick = null)
        Spacer(Modifier.width(AppDimens.Space))
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(label, style = MaterialTheme.typography.bodyLarge)
            if (description != null) {
                Text(description, style = AppText.caption, color = LocalAppColors.current.muted)
            }
        }
    }
}
