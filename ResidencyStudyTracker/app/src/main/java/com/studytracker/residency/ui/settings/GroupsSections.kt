package com.studytracker.residency.ui.settings

import com.studytracker.residency.ui.components.Collapsible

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
    var groupsDraft by remember(c.groups) { mutableStateOf(c.groups) }
    var orderDraft by remember(c.settings.groupOrder) { mutableStateOf(c.settings.groupOrder) }
    val dirty = groupsDraft != c.groups || orderDraft != c.settings.groupOrder
    SettingsCard("Groups") {
        Text("Changes here stay as drafts until you confirm them. Confirming updates the shared study data and recalculates the schedule.", style = AppText.caption, color = colors.muted)
        orderDraft.forEachIndexed { idx, g ->
            val cfg = groupsDraft.firstOrNull { it.id == g } ?: return@forEachIndexed
            if (idx > 0) HorizontalDivider(color = colors.outline)
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                GroupDot(g)
                Spacer(Modifier.width(AppDimens.Space))
                Text("Group ${g.name}", style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
                TextButton(onClick = {
                    val next = orderDraft.toMutableList()
                    val j = idx - 1
                    if (j >= 0) { val old = next[j]; next[j] = next[idx]; next[idx] = old; orderDraft = next }
                }, enabled = idx > 0, modifier = Modifier.heightIn(min = AppDimens.MinTouch)) { Text("Earlier") }
                TextButton(onClick = {
                    val next = orderDraft.toMutableList()
                    val j = idx + 1
                    if (j in next.indices) { val old = next[j]; next[j] = next[idx]; next[idx] = old; orderDraft = next }
                }, enabled = idx < orderDraft.lastIndex, modifier = Modifier.heightIn(min = AppDimens.MinTouch)) { Text("Later") }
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
                    IntField("Fallback total", cfg.total, vm::postMessage, Modifier.weight(1f)) { value ->
                        groupsDraft = groupsDraft.map { if (it.id == g) it.copy(total = value) else it }
                    }
                }
                IntField("Baseline per day", cfg.baselinePace, vm::postMessage, Modifier.weight(1f)) { value ->
                    groupsDraft = groupsDraft.map { if (it.id == g) it.copy(baselinePace = value) else it }
                }
            }
            val scheduledDays = PaceEngine.readingDays(c, g).size
            val scheduledPace = if (scheduledDays > 0) PaceEngine.effectiveGroupTotal(c, g).toDouble() / scheduledDays else 0.0
            Text(if (scheduledDays > 0) "Currently active: ${"%.1f".format(scheduledPace)} pages/day · $scheduledDays reading days" else "No reading days currently assigned", style = AppText.caption, color = colors.muted)
            if (!countsComplete) Text("${groupSubjects.count { it.pages != null }} of ${groupSubjects.size} subject page counts entered. The fallback total is used until all are entered.", style = AppText.caption, color = colors.muted)
        }
        if (dirty) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(AppDimens.Space)) {
                Button(onClick = { vm.saveGroups(groupsDraft, orderDraft) }, modifier = Modifier.weight(1f).heightIn(min = AppDimens.MinTouch)) { Text("Confirm group settings") }
                OutlinedButton(onClick = { groupsDraft = c.groups; orderDraft = c.settings.groupOrder }, modifier = Modifier.heightIn(min = AppDimens.MinTouch)) { Text("Discard") }
            }
        } else {
            Text("Group settings are up to date.", style = AppText.caption, color = colors.muted)
        }
        Collapsible("advanced segments") {
        HorizontalDivider(color = colors.outline)
        Text(if (c.settings.placeholderSegments) "Segments are automatically built from the confirmed group settings." else "Segments were set by hand.", style = MaterialTheme.typography.bodyMedium)
        OutlinedButton(onClick = vm::rebuildSegments, modifier = Modifier.fillMaxWidth().heightIn(min = AppDimens.MinTouch)) { Text("Rebuild segments from baselines") }
        if (editor == null) {
            Text(c.segments.joinToString("  ·  ") { "${it.group.name} ${it.fromDay}–${it.toDay}" }, style = AppText.caption, color = colors.muted)
            OutlinedButton(onClick = vm::startSegmentEdit, modifier = Modifier.fillMaxWidth().heightIn(min = AppDimens.MinTouch)) { Text("Edit segments manually") }
        } else {
            Text("Manual segments (day numbers)", style = MaterialTheme.typography.titleSmall)
            editor.draft.forEachIndexed { i, segment ->
                key(i) {
                    Column(verticalArrangement = Arrangement.spacedBy(AppDimens.Space)) {
                        Row(horizontalArrangement = Arrangement.spacedBy(AppDimens.Space)) {
                            GroupId.entries.forEach { g ->
                                FilterChip(selected = segment.group == g, onClick = { vm.setSegmentGroup(i, g) }, label = { Text(g.name) }, modifier = Modifier.heightIn(min = AppDimens.MinTouch))
                            }
                        }
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(AppDimens.Space)) {
                            IntField("From day", segment.fromDay, vm::postMessage, Modifier.weight(1f)) { vm.setSegmentFrom(i, it) }
                            IntField("To day", segment.toDay, vm::postMessage, Modifier.weight(1f)) { vm.setSegmentTo(i, it) }
                        }
                        TextButton(onClick = { vm.removeSegment(i) }, modifier = Modifier.heightIn(min = AppDimens.MinTouch)) { Text("Remove segment ${i + 1}", color = colors.bad) }
                    }
                }
            }
            OutlinedButton(onClick = vm::addSegment, modifier = Modifier.fillMaxWidth().heightIn(min = AppDimens.MinTouch)) { Text("Add segment") }
            val ig = editor.integrity
            StatusBanner(summary = if (ig.ok) "Integrity OK" else (ig.messages.firstOrNull() ?: "Integrity check failed"), details = ig.messages, kind = if (ig.ok) StatusKind.Ok else StatusKind.Error, initiallyExpanded = !ig.ok)
            Text("Reading days: ${ig.readingDays} of ${ig.expectedReadingDays}", style = AppText.caption, color = colors.muted)
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(AppDimens.Space)) {
                Button(onClick = vm::saveSegments, modifier = Modifier.weight(1f).heightIn(min = AppDimens.MinTouch)) { Text(if (ig.ok) "Save segments" else "Save anyway") }
                TextButton(onClick = vm::cancelSegmentEdit, modifier = Modifier.heightIn(min = AppDimens.MinTouch)) { Text("Cancel") }
            }
        }
        }
    }
    val bDaysNow = PaceEngine.readingDays(c, GroupId.B).size
    val cDaysNow = PaceEngine.readingDays(c, GroupId.C).size
    val bSchedulePace = if (bDaysNow > 0) (PaceEngine.effectiveGroupTotal(c, GroupId.B).toDouble() / bDaysNow).toInt().coerceAtLeast(1) else 1
    val cSchedulePace = if (cDaysNow > 0) (PaceEngine.effectiveGroupTotal(c, GroupId.C).toDouble() / cDaysNow).toInt().coerceAtLeast(1) else 1
    var groupBPace by remember(c.settings.paceRoundId, c.segments, bDaysNow, cDaysNow) { mutableStateOf(bSchedulePace.toString()) }
    var groupCPace by remember(c.settings.paceRoundId, c.segments, bDaysNow, cDaysNow) { mutableStateOf(cSchedulePace.toString()) }
    Collapsible("advanced pace") {
    SettingsCard("Adjust remaining Group B / C pace") {
        Text("Applying a target confirms this pace adjustment and recalculates the other group's remaining allocation.", style = AppText.caption, color = colors.muted)
        OutlinedTextField(value = groupBPace, onValueChange = { groupBPace = it.filter(Char::isDigit).take(5) }, label = { Text("Group B target (pages/day)") }, singleLine = true, keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(keyboardType = KeyboardType.Number), modifier = Modifier.fillMaxWidth())
        Button(onClick = { vm.adjustRemainingGroupPace(GroupId.B, groupBPace.toIntOrNull() ?: 0) }, enabled = (groupBPace.toIntOrNull() ?: 0) > 0, modifier = Modifier.fillMaxWidth().heightIn(min = AppDimens.MinTouch)) { Text("Confirm Group B pace") }
        OutlinedTextField(value = groupCPace, onValueChange = { groupCPace = it.filter(Char::isDigit).take(5) }, label = { Text("Group C target (pages/day)") }, singleLine = true, keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(keyboardType = KeyboardType.Number), modifier = Modifier.fillMaxWidth())
        Button(onClick = { vm.adjustRemainingGroupPace(GroupId.C, groupCPace.toIntOrNull() ?: 0) }, enabled = (groupCPace.toIntOrNull() ?: 0) > 0, modifier = Modifier.fillMaxWidth().heightIn(min = AppDimens.MinTouch)) { Text("Confirm Group C pace") }
    }
    }
}

@Composable
internal fun SubjectsSection(c: PlanConfig, vm: SettingsViewModel) {
    val colors = LocalAppColors.current
    var subjectsDraft by remember(c.subjects) { mutableStateOf(c.subjects) }
    var newSubject by remember { mutableStateOf("") }
    val dirty = subjectsDraft != c.subjects
    fun moveDraft(name: String, delta: Int) {
        val currentIndex = subjectsDraft.indexOfFirst { it.name == name }
        if (currentIndex < 0) return
        val group = subjectsDraft[currentIndex].group
        val indices = subjectsDraft.indices.filter { subjectsDraft[it].group == group }
        val position = indices.indexOf(currentIndex)
        val targetIndex = indices.getOrNull(position + delta) ?: return
        subjectsDraft = subjectsDraft.toMutableList().also { list ->
            val old = list[currentIndex]; list[currentIndex] = list[targetIndex]; list[targetIndex] = old
        }
    }
    SettingsCard("Subjects") {
        val booksWithPages = subjectsDraft.count { it.pages != null }
        val allPageCountsSet = subjectsDraft.isNotEmpty() && booksWithPages == subjectsDraft.size
        if (allPageCountsSet) {
            Text("Confirmed total page count", style = MaterialTheme.typography.titleSmall, color = colors.muted)
            Text("${subjectsDraft.sumOf { it.pages ?: 0 }} pages", style = MaterialTheme.typography.headlineSmall)
        } else {
            Text("Total page count not confirmed yet", style = MaterialTheme.typography.titleSmall)
            Text(if (subjectsDraft.isEmpty()) "Add your books to calculate a confirmed total." else "$booksWithPages of ${subjectsDraft.size} books have page counts. The total will be confirmed when every book has a page count.", style = AppText.caption, color = colors.muted)
        }
        HorizontalDivider(color = colors.outline)
        Text("Book group, order and page-count edits are drafts. Confirm once to update the shared study data and rebuild the affected schedule.", style = AppText.caption, color = colors.muted)
        subjectsDraft.groupBy { it.group }.forEach { (g, list) ->
            Text("Group ${g.name}", style = MaterialTheme.typography.titleSmall, color = colors.group(g))
            list.forEachIndexed { index, subject ->
                key(subject.name) {
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Text("${index + 1}. ${subject.name}", style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
                        TextButton(onClick = { moveDraft(subject.name, -1) }, enabled = index > 0, modifier = Modifier.heightIn(min = AppDimens.MinTouch)) { Text("↑") }
                        TextButton(onClick = { moveDraft(subject.name, 1) }, enabled = index < list.lastIndex, modifier = Modifier.heightIn(min = AppDimens.MinTouch)) { Text("↓") }
                    }
                    CommitField(label = "Pages", current = subject.pages?.toString() ?: "", modifier = Modifier.fillMaxWidth(), keyboard = KeyboardType.Number) { raw ->
                        val normalized = PlanTextUtil.normalize(raw).trim()
                        if (normalized.isEmpty()) {
                            subjectsDraft = subjectsDraft.map { if (it.name == subject.name) it.copy(pages = null) else it }; true
                        } else {
                            val pages = normalized.toIntOrNull()
                            if (pages == null || pages < 0) { vm.postMessage("Enter a valid non-negative page count for ${subject.name}"); false }
                            else { subjectsDraft = subjectsDraft.map { if (it.name == subject.name) it.copy(pages = pages) else it }; true }
                        }
                    }
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(AppDimens.Space)) {
                        Text("Assigned group", style = AppText.caption, color = colors.muted)
                        GroupId.entries.forEach { target ->
                            FilterChip(selected = subject.group == target, onClick = { subjectsDraft = subjectsDraft.map { if (it.name == subject.name) it.copy(group = target) else it } }, label = { Text(target.name) }, modifier = Modifier.heightIn(min = AppDimens.MinTouch))
                        }
                    }
                }
            }
        }
        HorizontalDivider(color = colors.outline)
        Text("Add a subject", style = MaterialTheme.typography.titleSmall)
        OutlinedTextField(value = newSubject, onValueChange = { newSubject = it }, label = { Text("Subject name") }, singleLine = true, modifier = Modifier.fillMaxWidth())
        Button(onClick = {
            val name = newSubject.trim()
            if (name.isNotEmpty() && subjectsDraft.none { it.name.equals(name, ignoreCase = true) }) {
                subjectsDraft = subjectsDraft + com.studytracker.residency.domain.Subject(name, GroupId.B, null)
                newSubject = ""
            } else vm.postMessage("Enter a new, unique subject name")
        }, enabled = newSubject.isNotBlank(), modifier = Modifier.fillMaxWidth().heightIn(min = AppDimens.MinTouch)) { Text("Add to draft") }
        if (dirty) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(AppDimens.Space)) {
                Button(onClick = { vm.saveSubjects(subjectsDraft) }, modifier = Modifier.weight(1f).heightIn(min = AppDimens.MinTouch)) { Text("Confirm book changes") }
                OutlinedButton(onClick = { subjectsDraft = c.subjects }, modifier = Modifier.heightIn(min = AppDimens.MinTouch)) { Text("Discard") }
            }
        } else Text("Book settings are up to date.", style = AppText.caption, color = colors.muted)
    }
}
