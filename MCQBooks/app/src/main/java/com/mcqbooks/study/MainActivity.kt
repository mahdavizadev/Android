package com.mcqbooks.study

import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.mcqbooks.study.ui.AppRoot
import com.mcqbooks.study.ui.book.BookViewModel
import com.mcqbooks.study.ui.library.LibraryViewModel
import com.mcqbooks.study.ui.settings.SettingsViewModel
import com.mcqbooks.study.ui.study.StudyViewModel
import com.mcqbooks.study.ui.theme.McqTheme
import com.mcqbooks.study.data.settings.ThemePalette
import com.mcqbooks.study.ui.theme.isDark

class MainActivity : ComponentActivity() {
    private val libraryViewModel: LibraryViewModel by viewModels()
    private val bookViewModel: BookViewModel by viewModels()
    private val studyViewModel: StudyViewModel by viewModels()
    private val settingsViewModel: SettingsViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val settings = (application as McqApp).settings
        setContent {
            val mode by settings.themeMode.collectAsStateWithLifecycle()
            val palette by settings.themePalette.collectAsStateWithLifecycle()
            val amoled by settings.amoled.collectAsStateWithLifecycle()
            val dynamicColor by settings.dynamicColor.collectAsStateWithLifecycle()
            val dark = mode.isDark()
            // Keeps the status and navigation bar icons readable when the app theme
            // differs from the system theme.
            DisposableEffect(dark) {
                enableEdgeToEdge(
                    statusBarStyle = SystemBarStyle.auto(Color.TRANSPARENT, Color.TRANSPARENT) { dark },
                    navigationBarStyle = SystemBarStyle.auto(
                        Color.argb(0xE6, 0xFF, 0xFF, 0xFF),
                        Color.argb(0x80, 0x1B, 0x1B, 0x1B),
                    ) { dark },
                )
                onDispose { }
            }
            val appFont by settingsViewModel.appFont.collectAsStateWithLifecycle()
            McqTheme(font = appFont, darkTheme = dark, amoled = amoled, dynamicColor = dynamicColor, palette = palette) {
                AppRoot(libraryViewModel, bookViewModel, studyViewModel, settingsViewModel)
            }
        }
    }
}
