package com.studytracker.residency.ui.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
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
import com.studytracker.residency.domain.GroupId
import com.studytracker.residency.domain.PlanConfig
import com.studytracker.residency.domain.PaceEngine
import com.studytracker.residency.plantext.PlanTextUtil
import com.studytracker.residency.ui.components.GroupDot
import com.studytracker.residency.ui.components.StatusBanner
import com.studytracker.residency.ui.components.StatusKind
import com.studytracker.residency.ui.theme.AppDimens
import com.studytracker.residency.ui.theme.AppText
import com.studytracker.residency.ui.theme.LocalAppColors

@Composable
internal fun GroupsSection(c: PlanConfig, editor: SegmentEditor?, vm: SettingsViewModel) {
    val colors = LocalAppColors.current
    SettingsCard("Groups") {
        c.settings.groupOrder.forEachIndexed { idx, g ->
            val cfg = c.groups.firstOrNull { it.id == g } ?: return@forEachIndexed
            if (idx > 0) HorizontalDivider(color = colors.outline)
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                GroupDot(g)
                Spacer(Modifier.width(AppDimens.Space))
                Text("Group ${g.name}", style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
                TextButton(
                    onClick = { vm.moveGroup(g, -1) },
                    enabled = idx > 0,
                    modifier = Modifier
                        .heightIn(min = AppDimens.MinTouch)
                        .semantics { contentDescription = "Move group ${g.name} earlier" }
                ) { Text("Earlier") }
                TextButton(
                    onClick = { vm.moveGroup(g, 1) },
                    enabled = idx < c.settings.groupOrder.lastIndex,
                    modifier = Modifier
                        .heightIn(min = AppDimens.MinTouch)
                        .semantics { contentDescription = "Move group ${g.name} later" }
                ) { Text("Later") }
            }
            val groupSubjects = c.subjects.filter { it.group == g }
            val countsComplete = groupSubjects.isNotEmpty() && groupSubjects.all { it.pages != null }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(AppDimens.Space)) {
                if (countsComplete) {
                    Column(Modifier.weight(1f)) {
                        Text("Confirmed total", style = AppText.caption, color = colors.muted)
                        Text("${PaceEngine.effectiveGroupTotal(c, g)} pages", style = MaterialTheme.typography.titleMedium)
                    }
                } else {
                    IntField("Fallback total", cfg.total, vm::postMessage, Modifier.weight(1f)) { vm.setGroupTotal(g, it) }
                }
                IntField("Baseline per day", cfg.baselinePace, vm::postMessage, Modifier.weight(1f)) { vm.setBaseline(g, it) }
            }
            val scheduledDays = PaceEngine.readingDays(c, g).size
            val scheduledPace = if (scheduledDays > 0) {
                PaceEngine.effectiveGroupTotal(c, g).toDouble() / scheduledDays
            } else 0.0
            Text(
                if (scheduledDays > 0) "Current schedule: ${"%.1f".format(scheduledPace)} pages/day · $scheduledDays reading days"
                else "No reading days currently assigned",
                style = AppText.caption,
                color = colors.muted
            )
            if (!countsComplete) {
                Text(
                    "${groupSubjects.count { it.pages != null }} of ${groupSubjects.size} subject page counts entered. The fallback total is used until all are entered.",
                    style = AppText.caption, color = colors.muted
                )
            }
        }
        HorizontalDivider(color = colors.outline)
        Text(
            if (c.settings.placeholderSegments) "Segments are placeholders built from the baselines."
            else "Segments were set by hand.",
            style = MaterialTheme.typography.bodyMedium
        )
        OutlinedButton(
            onClick = vm::rebuildSegments,
            modifier = Modifier.fillMaxWidth().heightIn(min = AppDimens.MinTouch)
        ) { Text("Rebuild segments from baselines") }

        if (editor == null) {
            Text(
                c.segments.joinToString("  \u00B7  ") { "${it.group.name} ${it.fromDay}\u2013${it.toDay}" },
                style = AppText.caption, color = colors.muted
            )
            OutlinedButton(
                onClick = vm::startSegmentEdit,
                modifier = Modifier.fillMaxWidth().heightIn(min = AppDimens.MinTouch)
            ) { Text("Edit segments manually") }
        } else {
            Text("Manual segments (day numbers)", style = MaterialTheme.typography.titleSmall)
            editor.draft.forEachIndexed { i, s ->
                key(i) {
                    Column(verticalArrangement = Arrangement.spacedBy(AppDimens.Space)) {
                        Row(horizontalArrangement = Arrangement.spacedBy(AppDimens.Space)) {
                            GroupId.entries.forEach { g ->
                                FilterChip(
                                    selected = s.group == g,
                                    onClick = { vm.setSegmentGroup(i, g) },
                                    label = { Text(g.name) },
                                    modifier = Modifier.heightIn(min = AppDimens.MinTouch)
                                )
                            }
                        }
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(AppDimens.Space)) {
                            IntField("From day", s.fromDay, vm::postMessage, Modifier.weight(1f)) { vm.setSegmentFrom(i, it) }
                            IntField("To day", s.toDay, vm::postMessage, Modifier.weight(1f)) { vm.setSegmentTo(i, it) }
                        }
                        TextButton(
                            onClick = { vm.removeSegment(i) },
                            modifier = Modifier.heightIn(min = AppDimens.MinTouch)
                        ) { Text("Remove segment ${i + 1}", color = colors.bad) }
                    }
                }
            }
            OutlinedButton(
                onClick = vm::addSegment,
                modifier = Modifier.fillMaxWidth().heightIn(min = AppDimens.MinTouch)
            ) { Text("Add segment") }
            val ig = editor.integrity
            StatusBanner(
                summary = if (ig.ok) "Integrity OK" else (ig.messages.firstOrNull() ?: "Integrity check failed"),
                details = ig.messages,
                kind = if (ig.ok) StatusKind.Ok else StatusKind.Error,
                initiallyExpanded = !ig.ok
            )
            Text(
                "Reading days: ${ig.readingDays} of ${ig.expectedReadingDays}",
                style = AppText.caption, color = colors.muted
            )
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(AppDimens.Space)) {
                Button(
                    onClick = vm::saveSegments,
                    modifier = Modifier.weight(1f).heightIn(min = AppDimens.MinTouch)
                ) { Text(if (ig.ok) "Save segments" else "Save anyway") }
                TextButton(
                    onClick = vm::cancelSegmentEdit,
                    modifier = Modifier.heightIn(min = AppDimens.MinTouch)
                ) { Text("Cancel") }
            }
        }
    }
    val bDaysNow = PaceEngine.readingDays(c, GroupId.B).size
    val cDaysNow = PaceEngine.readingDays(c, GroupId.C).size
    val bSchedulePace = if (bDaysNow > 0) (PaceEngine.effectiveGroupTotal(c, GroupId.B).toDouble() / bDaysNow).toInt().coerceAtLeast(1) else 1
    val cSchedulePace = if (cDaysNow > 0) (PaceEngine.effectiveGroupTotal(c, GroupId.C).toDouble() / cDaysNow).toInt().coerceAtLeast(1) else 1
    var groupBPace by remember(c.settings.paceRoundId, c.segments, bDaysNow, cDaysNow) { mutableStateOf(bSchedulePace.toString()) }
    var groupCPace by remember(c.settings.paceRoundId, c.segments, bDaysNow, cDaysNow) { mutableStateOf(cSchedulePace.toString()) }
    SettingsCard("Adjust remaining Group B / C pace") {
        Text(
            "You can adjust either group while Group A or B is current, as long as Group C has not started. The other group automatically receives the remaining days. Group A, today's assignment, completed work and logs stay unchanged.",
            style = AppText.caption,
            color = colors.muted
        )
        OutlinedTextField(
            value = groupBPace,
            onValueChange = { groupBPace = it.filter(Char::isDigit).take(5) },
            label = { Text("Group B target (pages/day)") },
            singleLine = true,
            keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(keyboardType = KeyboardType.Number),
            modifier = Modifier.fillMaxWidth()
        )
        Button(
            onClick = { vm.adjustRemainingGroupPace(GroupId.B, groupBPace.toIntOrNull() ?: 0) },
            enabled = (groupBPace.toIntOrNull() ?: 0) > 0,
            modifier = Modifier.fillMaxWidth().heightIn(min = AppDimens.MinTouch)
        ) { Text("Apply Group B pace") }
        OutlinedTextField(
            value = groupCPace,
            onValueChange = { groupCPace = it.filter(Char::isDigit).take(5) },
            label = { Text("Group C target (pages/day)") },
            singleLine = true,
            keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(keyboardType = KeyboardType.Number),
            modifier = Modifier.fillMaxWidth()
        )
        Button(
            onClick = { vm.adjustRemainingGroupPace(GroupId.C, groupCPace.toIntOrNull() ?: 0) },
            enabled = (groupCPace.toIntOrNull() ?: 0) > 0,
            modifier = Modifier.fillMaxWidth().heightIn(min = AppDimens.MinTouch)
        ) { Text("Apply Group C pace") }
    }

}

@Composable
internal fun SubjectsSection(c: PlanConfig, vm: SettingsViewModel) {
    val colors = LocalAppColors.current
    var newSubject by remember { mutableStateOf("") }
    SettingsCard("Subjects") {
        val booksWithPages = c.subjects.count { it.pages != null }
        val allPageCountsSet = c.subjects.isNotEmpty() && booksWithPages == c.subjects.size
        if (allPageCountsSet) {
            Text("Confirmed total page count", style = MaterialTheme.typography.titleSmall, color = colors.muted)
            Text(
                "${c.subjects.sumOf { it.pages ?: 0 }} pages",
                style = MaterialTheme.typography.headlineSmall
            )
        } else {
            Text("Total page count not confirmed yet", style = MaterialTheme.typography.titleSmall)
            Text(
                if (c.subjects.isEmpty()) {
                    "Add your books to calculate a confirmed total."
                } else {
                    "$booksWithPages of ${c.subjects.size} books have page counts. The total will be confirmed when every book has a page count."
                },
                style = AppText.caption,
                color = colors.muted
            )
        }
        HorizontalDivider(color = colors.outline)
        Text(
            "Set the reading order inside each group with the arrows. This order controls the recommended book ranges and the default book selected when you log today's reading. Group order is managed separately under Groups.",
            style = AppText.caption, color = colors.muted
        )
        c.settings.groupOrder.forEach { g ->
            val list = c.subjects.filter { it.group == g }
            if (list.isNotEmpty()) {
                Text("Group ${g.name}", style = MaterialTheme.typography.titleSmall, color = colors.group(g))
                list.forEachIndexed { index, s ->
                    key(s.name) {
                        Row(
                            Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                "${index + 1}. ${s.name}",
                                style = MaterialTheme.typography.titleSmall,
                                modifier = Modifier.weight(1f)
                            )
                            TextButton(
                                onClick = { vm.moveSubject(s.name, -1) },
                                enabled = index > 0,
                                modifier = Modifier
                                    .heightIn(min = AppDimens.MinTouch)
                                    .semantics { contentDescription = "Move ${s.name} earlier" }
                            ) { Text("↑") }
                            TextButton(
                                onClick = { vm.moveSubject(s.name, 1) },
                                enabled = index < list.lastIndex,
                                modifier = Modifier
                                    .heightIn(min = AppDimens.MinTouch)
                                    .semantics { contentDescription = "Move ${s.name} later" }
                            ) { Text("↓") }
                        }
                        CommitField(
                            label = "Pages",
                            current = s.pages?.toString() ?: "",
                            modifier = Modifier.fillMaxWidth(),
                            keyboard = KeyboardType.Number
                        ) { t ->
                            val n = PlanTextUtil.normalize(t).trim()
                            if (n.isEmpty()) {
                                vm.setSubjectPages(s.name, null)
                                true
                            } else {
                                val v = n.toIntOrNull()
                                if (v == null) {
                                    vm.postMessage("Enter whole pages for ${s.name}")
                                    false
                                } else {
                                    vm.setSubjectPages(s.name, v)
                                    true
                                }
                            }
                        }
                        Row(
                            Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(AppDimens.Space)
                        ) {
                            Text("Assigned group", style = AppText.caption, color = colors.muted)
                            GroupId.entries.forEach { target ->
                                FilterChip(
                                    selected = s.group == target,
                                    onClick = { vm.setSubjectGroup(s.name, target) },
                                    label = { Text(target.name) },
                                    modifier = Modifier.heightIn(min = AppDimens.MinTouch)
                                )
                            }
                        }
                    }
                }
            }
        }
        HorizontalDivider(color = colors.outline)
        Text("Add a subject", style = MaterialTheme.typography.titleSmall)
        OutlinedTextField(
            value = newSubject,
            onValueChange = { newSubject = it },
            label = { Text("Subject name") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
        )
        Button(
            onClick = {
                vm.addSubject(newSubject)
                newSubject = ""
            },
            enabled = newSubject.isNotBlank(),
            modifier = Modifier.fillMaxWidth().heightIn(min = AppDimens.MinTouch)
        ) { Text("Add subject") }
    }
}
