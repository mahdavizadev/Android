package com.mcqbooks.study.ui.settings

import com.mcqbooks.study.ui.common.McqButton
import com.mcqbooks.study.ui.common.StepTitle
import com.mcqbooks.study.ui.common.FullScreenForm
import com.mcqbooks.study.ui.common.McqFilledTonalButton
import com.mcqbooks.study.ui.common.McqTextButton
import com.mcqbooks.study.ui.common.McqDialog
import com.mcqbooks.study.ui.common.McqTopBar
import androidx.compose.foundation.clickable
import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import com.mcqbooks.study.ui.theme.appColorScheme
import com.mcqbooks.study.ui.common.SectionCard
import com.mcqbooks.study.ui.common.ToggleRow
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.TextButton
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.mcqbooks.study.R
import com.mcqbooks.study.data.settings.ThemeMode
import com.mcqbooks.study.data.settings.ThemePalette
import com.mcqbooks.study.data.settings.QuestionTextSize
import com.mcqbooks.study.data.importer.QuestionRecoveryService
import com.mcqbooks.study.ui.common.BackButton
import com.mcqbooks.study.ui.study.rememberTick
import com.mcqbooks.study.ui.theme.Dimens
import java.time.LocalDate

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(viewModel: SettingsViewModel, onBack: () -> Unit) {
    val keepOn by viewModel.keepScreenOn.collectAsStateWithLifecycle()
    val haptics by viewModel.haptics.collectAsStateWithLifecycle()
    val autoNext by viewModel.autoNext.collectAsStateWithLifecycle()
    val theme by viewModel.themeMode.collectAsStateWithLifecycle()
    val palette by viewModel.themePalette.collectAsStateWithLifecycle()
    val amoled by viewModel.amoled.collectAsStateWithLifecycle()
    val appFont by viewModel.appFont.collectAsStateWithLifecycle()
    val dynamic by viewModel.dynamicColor.collectAsStateWithLifecycle()
    val questionTextSize by viewModel.questionTextSize.collectAsStateWithLifecycle()
    val busy by viewModel.busy.collectAsStateWithLifecycle()
    val message by viewModel.message.collectAsStateWithLifecycle()
    val libraryBooks by viewModel.libraryBooks.collectAsStateWithLifecycle()
    var showRecoveryDialog by remember { mutableStateOf(false) }
    var showHelp by remember { mutableStateOf(false) }
    var selectedBookId by remember { mutableStateOf<Long?>(null) }
    var chapterText by remember { mutableStateOf("1") }
    var afterText by remember { mutableStateOf("0") }
    var aiJson by remember { mutableStateOf("") }
    var bookMenu by remember { mutableStateOf(false) }
    val clipboard = LocalClipboardManager.current
    val selectedBook = libraryBooks.firstOrNull { it.id == selectedBookId } ?: libraryBooks.firstOrNull()
    val tick = rememberTick(haptics)
    val context = LocalContext.current
    val version = remember {
        runCatching { context.packageManager.getPackageInfo(context.packageName, 0).versionName }
            .getOrNull()
            .orEmpty()
    }

    LaunchedEffect(Unit) { viewModel.clearMessage() }

    val exportLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/json"),
    ) { uri: Uri? ->
        if (uri != null) viewModel.exportProgress(uri)
    }
    val importLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument(),
    ) { uri: Uri? ->
        if (uri != null) viewModel.importProgress(uri)
    }

    val examBackupLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/zip"),
    ) { uri: Uri? ->
        if (uri != null) viewModel.backupExams(uri)
    }
    val examRestoreLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument(),
    ) { uri: Uri? ->
        if (uri != null) viewModel.restoreExams(uri)
    }

    Scaffold(
        topBar = {
            McqTopBar(
                navigationIcon = { BackButton(onBack) },
                title = { Text(stringResource(R.string.settings_title)) },
            )
        },
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = Dimens.md, vertical = Dimens.sm),
            verticalArrangement = Arrangement.spacedBy(Dimens.md),
        ) {
            McqFilledTonalButton(onClick = { showHelp = true }, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) {
                Text(stringResource(R.string.help_open))
            }

            SectionCard(stringResource(R.string.study_section_appearance)) {
                Row(
                    modifier = Modifier.padding(horizontal = Dimens.sm),
                    horizontalArrangement = Arrangement.spacedBy(Dimens.sm),
                ) {
                    ThemeMode.entries.forEach { mode ->
                        val label = when (mode) {
                            ThemeMode.SYSTEM -> R.string.study_theme_system
                            ThemeMode.LIGHT -> R.string.study_theme_light
                            ThemeMode.DARK -> R.string.study_theme_dark
                        }
                        FilterChip(
                            selected = theme == mode,
                            onClick = {
                                tick()
                                viewModel.setThemeMode(mode)
                            },
                            label = { Text(stringResource(label)) },
                            leadingIcon = if (theme == mode) {
                                {
                                    Icon(
                                        painter = painterResource(R.drawable.ic_study_check),
                                        contentDescription = null,
                                        modifier = Modifier.size(18.dp),
                                    )
                                }
                            } else {
                                null
                            },
                        )
                    }
                }
                Text(stringResource(R.string.settings_color_theme), style = MaterialTheme.typography.titleSmall, modifier = Modifier.padding(horizontal = Dimens.sm))
                ColorCircles(palette, enabled = !(dynamic && Build.VERSION.SDK_INT >= 31)) { tick(); viewModel.setThemePalette(it) }
                ToggleRow(
                    title = stringResource(R.string.study_amoled),
                    note = stringResource(R.string.study_amoled_note),
                    checked = amoled,
                    onChange = {
                        tick()
                        viewModel.setAmoled(it)
                    },
                )

                // Dynamic colour needs Android 12 or newer.
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    ToggleRow(
                        title = stringResource(R.string.study_dynamic),
                        note = stringResource(R.string.study_dynamic_note),
                        checked = dynamic,
                        onChange = {
                            tick()
                            viewModel.setDynamicColor(it)
                        },
                    )
                }
                if (dynamic && android.os.Build.VERSION.SDK_INT >= 31) {
                    Text(
                        text = stringResource(R.string.theme_wallpaper_note),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.padding(horizontal = Dimens.sm),
                    )
                }
                Text(stringResource(R.string.settings_font), style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(horizontal = Dimens.sm))
                com.mcqbooks.study.data.settings.AppFont.entries.forEach { font ->
                    Row(
                        Modifier.fillMaxWidth().clickable { tick(); viewModel.setAppFont(font) }.padding(horizontal = Dimens.sm, vertical = Dimens.xs),
                        verticalAlignment = androidx.compose.ui.Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(Dimens.sm),
                    ) {
                        androidx.compose.material3.RadioButton(selected = appFont == font, onClick = null)
                        Column {
                            val family = com.mcqbooks.study.ui.theme.appFontFamily(font)
                            Text(if (font == com.mcqbooks.study.data.settings.AppFont.PHONE) stringResource(R.string.settings_font_phone) else font.name.lowercase().replaceFirstChar { it.uppercase() }, fontFamily = family)
                            Text(stringResource(R.string.t_a_45_year_old_patient), style = MaterialTheme.typography.bodySmall, fontFamily = family)
                        }
                    }
                }

                Text(stringResource(R.string.settings_text_size), style = MaterialTheme.typography.bodyLarge, modifier = Modifier.padding(horizontal = Dimens.sm).padding(top = Dimens.sm))
                Row(Modifier.padding(horizontal = Dimens.sm), horizontalArrangement = Arrangement.spacedBy(Dimens.sm)) {
                    QuestionTextSize.entries.forEach { size ->
                        FilterChip(selected = questionTextSize == size, onClick = { tick(); viewModel.setQuestionTextSize(size) }, label = { Text(size.name.lowercase().replaceFirstChar { it.uppercase() }) })
                    }
                }
                Text(
                    stringResource(R.string.settings_text_size_note),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = Dimens.sm),
                )
                Text(
                    text = stringResource(R.string.theme_note),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = Dimens.sm),
                )
            }

            SectionCard(stringResource(R.string.study_section_study)) {
                ToggleRow(
                    title = stringResource(R.string.study_auto_next),
                    note = stringResource(R.string.study_auto_next_note),
                    checked = autoNext,
                    onChange = {
                        tick()
                        viewModel.setAutoNext(it)
                    },
                )
                ToggleRow(
                    title = stringResource(R.string.study_keep_on),
                    note = stringResource(R.string.study_keep_on_note),
                    checked = keepOn,
                    onChange = {
                        tick()
                        viewModel.setKeepScreenOn(it)
                    },
                )
                ToggleRow(
                    title = stringResource(R.string.study_haptics),
                    note = stringResource(R.string.study_haptics_note),
                    checked = haptics,
                    onChange = {
                        tick()
                        viewModel.setHaptics(it)
                    },
                )
            }

            SectionCard(stringResource(R.string.study_section_data)) {
                Text(
                    text = stringResource(R.string.study_data_note),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = Dimens.sm),
                )
                McqFilledTonalButton(
                    onClick = { exportLauncher.launch("mcq-progress-${LocalDate.now()}.json") },
                    enabled = !busy,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 52.dp),
                ) { Text(stringResource(R.string.study_export)) }
                McqFilledTonalButton(
                    onClick = { importLauncher.launch(arrayOf("*/*")) },
                    enabled = !busy,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 52.dp),
                ) { Text(stringResource(R.string.study_import)) }
                McqFilledTonalButton(
                    onClick = { examBackupLauncher.launch("mcq-exams-${LocalDate.now()}.zip") },
                    enabled = !busy,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 52.dp),
                ) { Text(stringResource(R.string.exam_backup)) }
                McqFilledTonalButton(
                    onClick = { examRestoreLauncher.launch(arrayOf("*/*")) },
                    enabled = !busy,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 52.dp),
                ) { Text(stringResource(R.string.exam_restore)) }
                if (busy) LinearProgressIndicator(Modifier.fillMaxWidth())
                message?.let {
                    Surface(
                        shape = RoundedCornerShape(Dimens.cornerSm),
                        color = MaterialTheme.colorScheme.secondaryContainer,
                        contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text(
                            text = it,
                            style = MaterialTheme.typography.bodyMedium,
                            modifier = Modifier.padding(Dimens.md),
                        )
                    }
                }
            }

            SectionCard(stringResource(R.string.settings_tools)) {
                Column(
                    modifier = Modifier.padding(horizontal = Dimens.sm),
                    verticalArrangement = Arrangement.spacedBy(Dimens.xs),
                ) {
                    Text(
                        stringResource(R.string.settings_tools_note),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    McqFilledTonalButton(
                        onClick = { clipboard.setText(AnnotatedString(QuestionRecoveryService.AI_PROMPT.trim())) },
                        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                    ) { Text(stringResource(R.string.settings_copy_prompt)) }
                    McqFilledTonalButton(
                        onClick = { showRecoveryDialog = true },
                        enabled = libraryBooks.isNotEmpty(),
                        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                    ) { Text(stringResource(R.string.settings_add_ai)) }
                }
            }

            SectionCard(stringResource(R.string.study_section_about)) {
                Column(
                    modifier = Modifier.padding(horizontal = Dimens.sm),
                    verticalArrangement = Arrangement.spacedBy(Dimens.xs),
                ) {
                    Text(
                        text = stringResource(R.string.app_name),
                        style = MaterialTheme.typography.titleMedium,
                    )
                    if (version.isNotEmpty()) {
                        Text(
                            text = stringResource(R.string.study_about_version, version),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Text(
                        text = stringResource(R.string.study_about_text),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }

    if (showHelp) HelpScreen { showHelp = false }

    if (showRecoveryDialog) {
        FullScreenForm(
            title = stringResource(R.string.settings_recover_title),
            onClose = { showRecoveryDialog = false },
            bottom = {
                McqButton(
                    modifier = Modifier.fillMaxWidth(),
                    enabled = selectedBook != null && chapterText.toIntOrNull()?.let { it > 0 } == true && afterText.toIntOrNull() != null && aiJson.isNotBlank(),
                    onClick = {
                        val book = selectedBook ?: return@McqButton
                        viewModel.addAiQuestion(book.id, chapterText.toInt(), afterText.toInt(), aiJson)
                        showRecoveryDialog = false
                        aiJson = ""
                    },
                ) { Text(stringResource(R.string.settings_add_question)) }
            },
        ) {
            StepTitle(1, stringResource(R.string.recover_step1))
            Box {
                McqTextButton(onClick = { bookMenu = true }) { Text(selectedBook?.name ?: stringResource(R.string.settings_choose_book)) }
                DropdownMenu(expanded = bookMenu, onDismissRequest = { bookMenu = false }) {
                    libraryBooks.forEach { book ->
                        DropdownMenuItem(
                            text = { Text(book.name) },
                            onClick = { selectedBookId = book.id; bookMenu = false },
                        )
                    }
                }
            }
            StepTitle(2, stringResource(R.string.recover_step2))
            Text(stringResource(R.string.settings_recover_help), style = MaterialTheme.typography.bodySmall)
            OutlinedTextField(value = chapterText, onValueChange = { chapterText = it.filter(Char::isDigit) }, label = { Text(stringResource(R.string.settings_chapter_number)) }, singleLine = true, modifier = Modifier.fillMaxWidth())
            OutlinedTextField(value = afterText, onValueChange = { afterText = it.filter(Char::isDigit) }, label = { Text(stringResource(R.string.settings_insert_after)) }, singleLine = true, modifier = Modifier.fillMaxWidth())
            StepTitle(3, stringResource(R.string.recover_step3))
            OutlinedTextField(
                value = aiJson, onValueChange = { aiJson = it },
                label = { Text(stringResource(R.string.settings_paste_json)) },
                placeholder = { Text(stringResource(R.string.t_question_options)) },
                modifier = Modifier.fillMaxWidth().heightIn(min = 180.dp), minLines = 6,
            )
        }
    }
}

/** One round swatch per color theme; the chosen one has a ring and a check. */
@Composable
private fun ColorCircles(selected: ThemePalette, enabled: Boolean, onSelect: (ThemePalette) -> Unit) {
    val dark = MaterialTheme.colorScheme.background.luminance() < 0.5f
    Row(
        Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = Dimens.xs).alpha(if (enabled) 1f else 0.4f),
    ) {
        ThemePalette.entries.forEach { preset ->
            val name = preset.name.lowercase().replaceFirstChar { it.uppercase() }
            val colors = appColorScheme(preset, dark)
            val chosen = preset == selected
            Box(
                Modifier.size(48.dp)
                    .selectable(selected = chosen, enabled = enabled, role = Role.RadioButton) { onSelect(preset) }
                    .semantics { contentDescription = name },
                contentAlignment = Alignment.Center,
            ) {
                if (chosen) Box(Modifier.size(44.dp).border(2.dp, MaterialTheme.colorScheme.onSurface, CircleShape))
                Box(Modifier.size(34.dp).background(colors.primary, CircleShape), contentAlignment = Alignment.Center) {
                    if (chosen) Icon(painterResource(R.drawable.ic_study_check), null, Modifier.size(18.dp), tint = colors.onPrimary)
                }
            }
        }
    }
    Text(
        selected.name.lowercase().replaceFirstChar { it.uppercase() },
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(horizontal = Dimens.sm),
    )
}
