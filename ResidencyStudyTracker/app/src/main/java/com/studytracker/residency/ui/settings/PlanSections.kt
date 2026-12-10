package com.studytracker.residency.ui.settings

import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardType
import com.studytracker.residency.domain.Jalali
import com.studytracker.residency.domain.PlanConfig
import com.studytracker.residency.domain.PaceMode
import com.studytracker.residency.domain.ThemeMode
import com.studytracker.residency.domain.ThemePalette
import com.studytracker.residency.ui.components.formatFigure
import com.studytracker.residency.ui.theme.AppDimens
import com.studytracker.residency.ui.theme.AppText
import com.studytracker.residency.ui.theme.LocalAppColors

@Composable
internal fun PlanSection(c: PlanConfig, vm: SettingsViewModel, onOpenImport: () -> Unit) {
    val colors = LocalAppColors.current
    SettingsCard("Plan") {
        Button(
            onClick = onOpenImport,
            modifier = Modifier.fillMaxWidth().heightIn(min = AppDimens.MinTouch)
        ) { Text("Import plan text") }
        DateRow("Day 1", c.settings.anchor, vm::setAnchor)
        DateRow("Exam date", c.settings.exam, vm::setExamDate)
        DoubleField("Hours per day", c.settings.hoursPerDay, vm::postMessage, Modifier.fillMaxWidth()) { vm.setHours(it) }
        IntField("Block length (minutes)", c.settings.blockMinutes, vm::postMessage, Modifier.fillMaxWidth()) {
            vm.setBlockMinutes(it)
        }
        val blocks = c.settings.hoursPerDay * 60.0 / c.settings.blockMinutes.coerceAtLeast(1)
        Text("${formatFigure(blocks, 1)} blocks per day", style = AppText.caption, color = colors.muted)
        HorizontalDivider(color = colors.outline)
        Text("Pace calculation", style = MaterialTheme.typography.titleSmall)
        SelectRow(
            selected = c.settings.paceMode == PaceMode.UNIFIED,
            label = "One pace for all subjects",
            description = "Combines all subject pages into one daily target in every round.",
            onClick = { vm.setPaceMode(PaceMode.UNIFIED) }
        )
        SelectRow(
            selected = c.settings.paceMode == PaceMode.GROUPS,
            label = "Separate A / B / C pace",
            description = "Calculates each group separately, with unfinished pages carried forward.",
            onClick = { vm.setPaceMode(PaceMode.GROUPS) }
        )
    }
}

@Composable
internal fun AppearanceSection(c: PlanConfig, vm: SettingsViewModel) {
    val colors = LocalAppColors.current
    SettingsCard("Appearance") {
        Text("Color palette", style = MaterialTheme.typography.titleSmall)
        ThemePalette.entries.forEach { palette ->
            SelectRow(
                selected = c.settings.themePalette == palette,
                label = when (palette) {
                    ThemePalette.ROUNDS -> "Classic · Teal"
                    ThemePalette.CLAUDE -> "Warm · Terracotta"
                    ThemePalette.OCEAN -> "Ocean · Blue"
                    ThemePalette.LAVENDER -> "Lavender · Violet"
                },
                description = when (palette) {
                    ThemePalette.ROUNDS -> "The original navy and teal identity"
                    ThemePalette.CLAUDE -> "Warm ivory, graphite and soft terracotta"
                    ThemePalette.OCEAN -> "Cool blue tones with crisp contrast"
                    ThemePalette.LAVENDER -> "Soft violet with a calm neutral base"
                },
                onClick = { vm.setThemePalette(palette) }
            )
        }
        HorizontalDivider(color = colors.outline)
        Text("Theme mode", style = MaterialTheme.typography.titleSmall)
        ThemeMode.entries.forEach { mode ->
            SelectRow(
                selected = c.settings.theme == mode,
                label = when (mode) {
                    ThemeMode.SYSTEM -> "Follow system"
                    ThemeMode.LIGHT -> "Light"
                    ThemeMode.DARK -> "Dark"
                },
                onClick = { vm.setTheme(mode) }
            )
        }
    }
}

@Composable
internal fun RoundsSection(c: PlanConfig, vm: SettingsViewModel) {
    val colors = LocalAppColors.current
    SettingsCard("Rounds") {
        c.rounds.forEachIndexed { i, r ->
            if (i > 0) HorizontalDivider(color = colors.outline)
            key(r.id) {
                CommitField("Round name", r.name, Modifier.fillMaxWidth(), KeyboardType.Text) { t ->
                    if (t.isBlank()) {
                        vm.postMessage("A round needs a name")
                        false
                    } else {
                        vm.updateRound(r.id, t, r.start, r.end)
                        true
                    }
                }
                DateRow("Starts", r.start, { vm.updateRound(r.id, r.name, it, r.end) })
                DateRow("Ends", r.end, { vm.updateRound(r.id, r.name, r.start, it) })
                SelectRow(
                    selected = c.settings.paceRoundId == r.id,
                    label = "Pace round",
                    description = "The daily pace runs on this round",
                    onClick = { vm.setPaceRound(r.id) }
                )
                TextButton(
                    onClick = { vm.removeRound(r.id) },
                    modifier = Modifier.heightIn(min = AppDimens.MinTouch)
                ) { Text("Remove ${r.name}", color = colors.bad) }
            }
        }
        Text(
            "If your pace or exam date changes, recalculate the remaining schedule. Finished rounds keep their dates and your study logs are not changed.",
            style = AppText.caption,
            color = colors.muted
        )
        OutlinedButton(
            onClick = vm::recalculateFutureSchedule,
            modifier = Modifier.fillMaxWidth().heightIn(min = AppDimens.MinTouch)
        ) { Text("Recalculate future schedule") }
        OutlinedButton(
            onClick = vm::addRound,
            modifier = Modifier.fillMaxWidth().heightIn(min = AppDimens.MinTouch)
        ) { Text("Add round") }
    }
}

@Composable
internal fun MocksSection(c: PlanConfig, vm: SettingsViewModel) {
    val colors = LocalAppColors.current
    var showAdd by remember { mutableStateOf(false) }
    SettingsCard("Mock days") {
        if (c.mockDates.isEmpty()) Text("No mock days.", style = AppText.caption, color = colors.muted)
        c.mockDates.sorted().forEach { d ->
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    "${Jalali.format(d)} \u00B7 Day ${c.dayOf(d)}",
                    style = MaterialTheme.typography.bodyLarge,
                    modifier = Modifier.weight(1f)
                )
                TextButton(
                    onClick = { vm.setMockExclusion(d, if ((c.mockDayExclusions[d] ?: 1.0) >= 0.75) 0.5 else 1.0) },
                    modifier = Modifier.heightIn(min = AppDimens.MinTouch)
                ) { Text("${if ((c.mockDayExclusions[d] ?: 1.0) >= 0.75) "1" else "0.5"} day excluded") }
                TextButton(
                    onClick = { vm.removeMock(d) },
                    modifier = Modifier
                        .heightIn(min = AppDimens.MinTouch)
                        .semantics { contentDescription = "Remove mock day ${Jalali.format(d)}" }
                ) { Text("Remove", color = colors.bad) }
            }
        }
        OutlinedButton(
            onClick = { showAdd = true },
            modifier = Modifier.fillMaxWidth().heightIn(min = AppDimens.MinTouch)
        ) { Text("Add mock day") }
    }
    if (showAdd) {
        JalaliDatePickerDialog(
            initial = c.mockDates.maxOrNull()?.plusDays(1) ?: c.settings.anchor,
            onDismiss = { showAdd = false },
            onConfirm = {
                showAdd = false
                vm.addMock(it)
            }
        )
    }
}
