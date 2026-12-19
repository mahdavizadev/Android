from pathlib import Path
base=Path("MCQBooks/app/src/main/java/com/mcqbooks/study")
def once(p,a,b):
 s=p.read_text(encoding="utf-8")
 if s.count(a)!=1: raise SystemExit(f"{p}: expected one anchor: {a[:70]!r}")
 p.write_text(s.replace(a,b,1),encoding="utf-8")
study=base/"ui/study/StudyScreen.kt"
once(study,'''                    textSize = questionTextSize,
                    fallback = {''','''                    textSize = questionTextSize,
                    correctAnswerLabel = question.answerLabel,
                    answerRevealed = revealed,
                    onOptionSelected = { _ ->
                        revealedId = question.questionId
                        viewModel.markSeen(question)
                        if (question.answerLabel.isNullOrBlank() && question.answerImagePath == null) {
                            answerDialogOpen = true
                        }
                    },
                    fallback = {''')
p=base/"ui/study/TextQuestionContent.kt"
s=p.read_text(encoding="utf-8").replace("import androidx.compose.foundation.background\n","import androidx.compose.foundation.background\nimport androidx.compose.foundation.clickable\n")
p.write_text(s,encoding="utf-8")
once(p,'''    correctAnswerLabel: String? = null,
    fallback: @Composable () -> Unit,''','''    correctAnswerLabel: String? = null,
    answerRevealed: Boolean = false,
    onOptionSelected: (String) -> Unit = {},
    fallback: @Composable () -> Unit,''')
once(p,'''    val size = textSize.questionSp()
    val colors = MaterialTheme.colorScheme''','''    val size = textSize.questionSp()
    val colors = MaterialTheme.colorScheme
    var selectedOptionLabel by remember(questionId) { mutableStateOf<String?>(null) }''')
once(p,'''                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    color = colors.surface,
                    contentColor = colors.onSurface,
                    shape = RoundedCornerShape(17.dp),
                    tonalElevation = 1.dp,
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 10.dp, vertical = 7.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {''','''                val isCorrect = correctAnswerLabel.matchesOption(option.label)
                val isSelected = selectedOptionLabel == option.label
                val showCorrect = answerRevealed && isCorrect
                val optionBackground = when {
                    isSelected && !isCorrect -> colors.errorContainer
                    showCorrect -> androidx.compose.ui.graphics.Color(0xFFDDF3E5)
                    else -> colors.surface
                }
                val optionForeground = when {
                    isSelected && !isCorrect -> colors.onErrorContainer
                    showCorrect -> androidx.compose.ui.graphics.Color(0xFF145C32)
                    else -> colors.onSurface
                }
                Surface(
                    modifier = Modifier.fillMaxWidth().clickable(enabled = !answerRevealed && !correctAnswerLabel.isNullOrBlank()) {
                        selectedOptionLabel = option.label
                        onOptionSelected(option.label)
                    },
                    color = optionBackground,
                    contentColor = optionForeground,
                    shape = RoundedCornerShape(17.dp),
                    tonalElevation = if (isSelected || showCorrect) 2.dp else 1.dp,
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 7.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {''')
once(p,'''                            text = option.text,
                            color = colors.onSurface,''','''                            text = option.text,
                            color = optionForeground,''')
once(p,'''                        if (correctAnswerLabel.matchesOption(option.label)) {
                            Surface(
                                color = androidx.compose.ui.graphics.Color(0xFFE2F4E8),
                                contentColor = androidx.compose.ui.graphics.Color(0xFF168344),
                                shape = RoundedCornerShape(50),
                            ) {
                                Text(
                                    text = "✓",
                                    fontSize = 17.sp,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp),
                                )
                            }
                        }''','''                        if (showCorrect || (isSelected && !isCorrect)) {
                            Surface(
                                color = if (showCorrect) androidx.compose.ui.graphics.Color(0xFFC7EBD4) else colors.error,
                                contentColor = if (showCorrect) androidx.compose.ui.graphics.Color(0xFF145C32) else colors.onError,
                                shape = RoundedCornerShape(50),
                            ) {
                                Text(
                                    text = if (showCorrect) "✓" else "✕",
                                    fontSize = 17.sp,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp),
                                )
                            }
                        }''')
# Keep answer-label matching tolerant of common Persian/Latin formats.
once(p,'''    val raw = trim().substringBefore(')').substringBefore(' ').trim().uppercase()''','''    val raw = Regex("(?i)(الف|ب|ج|د|[A-D])").find(this)?.value?.uppercase() ?: trim().uppercase()''')
# Persist five selectable accent palettes independently of light/dark mode.
p=base/"data/settings/Settings.kt"
once(p,"enum class ThemeMode { SYSTEM, LIGHT, DARK }","enum class ThemeMode { SYSTEM, LIGHT, DARK }\nenum class ThemePalette { ROSE, OCEAN, FOREST, LAVENDER, AMBER }")
once(p,'''    private val amoledBlack = MutableStateFlow(preferences.getBoolean(AMOLED, false))''','''    private val palette = MutableStateFlow(ThemePalette.entries.firstOrNull { it.name == preferences.getString(PALETTE, null) } ?: ThemePalette.ROSE)
    private val amoledBlack = MutableStateFlow(preferences.getBoolean(AMOLED, false))''')
once(p,"    val themeMode: StateFlow<ThemeMode> = theme.asStateFlow()","    val themeMode: StateFlow<ThemeMode> = theme.asStateFlow()\n    val themePalette: StateFlow<ThemePalette> = palette.asStateFlow()")
once(p,"    fun setAmoled(v: Boolean) {","    fun setThemePalette(value: ThemePalette) { preferences.edit().putString(PALETTE, value.name).apply(); palette.value = value }\n\n    fun setAmoled(v: Boolean) {")
once(p,'        const val AMOLED = "amoled"','        const val AMOLED = "amoled"\n        const val PALETTE = "theme_palette"')
p=base/"ui/settings/SettingsViewModel.kt"
s=p.read_text(encoding="utf-8").replace("import com.mcqbooks.study.data.settings.ThemeMode\n","import com.mcqbooks.study.data.settings.ThemeMode\nimport com.mcqbooks.study.data.settings.ThemePalette\n")
p.write_text(s,encoding="utf-8")
once(p,"    val themeMode: StateFlow<ThemeMode> = settings.themeMode","    val themeMode: StateFlow<ThemeMode> = settings.themeMode\n    val themePalette: StateFlow<ThemePalette> = settings.themePalette")
once(p,"    fun setThemeMode(value: ThemeMode) = settings.setThemeMode(value)","    fun setThemeMode(value: ThemeMode) = settings.setThemeMode(value)\n    fun setThemePalette(value: ThemePalette) = settings.setThemePalette(value)")
p=base/"MainActivity.kt"
s=p.read_text(encoding="utf-8").replace("import com.mcqbooks.study.ui.theme.McqTheme\n","import com.mcqbooks.study.ui.theme.McqTheme\nimport com.mcqbooks.study.data.settings.ThemePalette\n")
p.write_text(s,encoding="utf-8")
once(p,"            val mode by settings.themeMode.collectAsStateWithLifecycle()","            val mode by settings.themeMode.collectAsStateWithLifecycle()\n            val palette by settings.themePalette.collectAsStateWithLifecycle()")
once(p,"McqTheme(darkTheme = dark, amoled = amoled, dynamicColor = dynamicColor)","McqTheme(darkTheme = dark, amoled = amoled, dynamicColor = dynamicColor, palette = palette)")
p=base/"ui/theme/Theme.kt"
s=p.read_text(encoding="utf-8").replace("import com.mcqbooks.study.data.settings.ThemeMode\n","import com.mcqbooks.study.data.settings.ThemeMode\nimport com.mcqbooks.study.data.settings.ThemePalette\n")
p.write_text(s,encoding="utf-8")
once(p,'''    dynamicColor: Boolean = true,
    content: @Composable () -> Unit,''','''    dynamicColor: Boolean = true,
    palette: ThemePalette = ThemePalette.ROSE,
    content: @Composable () -> Unit,''')
once(p,'''    val scheme = if (darkTheme && amoled) {
        base.copy(
            background = Color.Black,
            surface = Color.Black,
            surfaceContainerLowest = Color.Black,
            surfaceContainerLow = Color(0xFF0A0A0A),
            surfaceContainer = Color(0xFF111113),
            surfaceContainerHigh = Color(0xFF18181B),
            surfaceContainerHighest = Color(0xFF212125),
        )
    } else {
        base
    }''','''    val accent = when (palette) {
        ThemePalette.ROSE -> Triple(Color(0xFFC62F4D), Color(0xFFFFD9DE), Color(0xFF40000F))
        ThemePalette.OCEAN -> Triple(Color(0xFF176B87), Color(0xFFC8EAF5), Color(0xFF001F2A))
        ThemePalette.FOREST -> Triple(Color(0xFF39734B), Color(0xFFD2EBD7), Color(0xFF092713))
        ThemePalette.LAVENDER -> Triple(Color(0xFF7056A8), Color(0xFFE9DDFF), Color(0xFF251047))
        ThemePalette.AMBER -> Triple(Color(0xFF986000), Color(0xFFFFE2B3), Color(0xFF2D1900))
    }
    val paletteScheme = base.copy(
        primary = accent.first,
        onPrimary = Color.White,
        background = if (darkTheme) base.background else when (palette) {
            ThemePalette.ROSE -> Color(0xFFFBF6EF)
            ThemePalette.OCEAN -> Color(0xFFF0F7FA)
            ThemePalette.FOREST -> Color(0xFFF2F7F0)
            ThemePalette.LAVENDER -> Color(0xFFF6F2FB)
            ThemePalette.AMBER -> Color(0xFFFAF5E9)
        },
        surface = if (darkTheme) base.surface else when (palette) {
            ThemePalette.ROSE -> Color(0xFFFBF6EF)
            ThemePalette.OCEAN -> Color(0xFFF7FBFD)
            ThemePalette.FOREST -> Color(0xFFF8FBF6)
            ThemePalette.LAVENDER -> Color(0xFFFBF9FE)
            ThemePalette.AMBER -> Color(0xFFFFFBF2)
        },
        surfaceContainerHigh = if (darkTheme) base.surfaceContainerHigh else when (palette) {
            ThemePalette.ROSE -> Color(0xFFECE3D7)
            ThemePalette.OCEAN -> Color(0xFFE0EDF2)
            ThemePalette.FOREST -> Color(0xFFE2EDE0)
            ThemePalette.LAVENDER -> Color(0xFFEAE3F3)
            ThemePalette.AMBER -> Color(0xFFF0E6D1)
        },
        primaryContainer = if (darkTheme) accent.first.copy(alpha = 0.34f) else accent.second,
        onPrimaryContainer = if (darkTheme) Color.White else accent.third,
        secondary = accent.first,
        secondaryContainer = if (darkTheme) accent.first.copy(alpha = 0.25f) else accent.second,
        onSecondaryContainer = if (darkTheme) Color.White else accent.third,
    )
    val scheme = if (darkTheme && amoled) {
        paletteScheme.copy(
            background = Color.Black,
            surface = Color.Black,
            surfaceContainerLowest = Color.Black,
            surfaceContainerLow = Color(0xFF0A0A0A),
            surfaceContainer = Color(0xFF111113),
            surfaceContainerHigh = Color(0xFF18181B),
            surfaceContainerHighest = Color(0xFF212125),
        )
    } else {
        paletteScheme
    }''')
p=base/"ui/settings/SettingsScreen.kt"
s=p.read_text(encoding="utf-8").replace("import androidx.compose.foundation.layout.Arrangement\n","import androidx.compose.foundation.layout.Arrangement\nimport androidx.compose.foundation.horizontalScroll\n").replace("import com.mcqbooks.study.data.settings.ThemeMode\n","import com.mcqbooks.study.data.settings.ThemeMode\nimport com.mcqbooks.study.data.settings.ThemePalette\n")
p.write_text(s,encoding="utf-8")
once(p,"    val theme by viewModel.themeMode.collectAsStateWithLifecycle()","    val theme by viewModel.themeMode.collectAsStateWithLifecycle()\n    val palette by viewModel.themePalette.collectAsStateWithLifecycle()")
once(p,'''                ToggleRow(
                    title = stringResource(R.string.study_amoled),''','''                Text("Color theme", style = MaterialTheme.typography.titleSmall, modifier = Modifier.padding(horizontal = Dimens.sm))
                Row(
                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = Dimens.sm),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    ThemePalette.entries.forEach { preset ->
                        val label = when (preset) {
                            ThemePalette.ROSE -> "Rose"
                            ThemePalette.OCEAN -> "Ocean"
                            ThemePalette.FOREST -> "Forest"
                            ThemePalette.LAVENDER -> "Lavender"
                            ThemePalette.AMBER -> "Amber"
                        }
                        FilterChip(selected = palette == preset, onClick = { tick(); viewModel.setThemePalette(preset) }, label = { Text(label) })
                    }
                }
                ToggleRow(
                    title = stringResource(R.string.study_amoled),''')
print("Applied interactive quiz feedback and five theme presets.")
