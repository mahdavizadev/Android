package com.studytracker.residency

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import android.graphics.Color as AndroidColor
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.studytracker.residency.domain.ThemeMode
import com.studytracker.residency.domain.ThemePalette
import com.studytracker.residency.ui.AppNav
import com.studytracker.residency.ui.theme.ResidencyTheme
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map

class MainActivity : ComponentActivity() {

    private val notificationPermissionLauncher =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
            if (granted) com.studytracker.residency.work.StudyPlanSurfaceUpdater.refresh(this)
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        val container = (application as ResidencyApp).container

        if (Build.VERSION.SDK_INT >= 33 &&
            checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            val permissionPrefs = getSharedPreferences("notification_permission", MODE_PRIVATE)
            if (!permissionPrefs.getBoolean("requested", false)) {
                permissionPrefs.edit().putBoolean("requested", true).apply()
                notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
        }

        setContent {
            val appearanceFlow = remember(container) {
                container.repo.config.map { it.settings }.distinctUntilChanged()
            }
            val appearance by appearanceFlow.collectAsStateWithLifecycle(initialValue = null)
            val themeMode = appearance?.theme ?: ThemeMode.SYSTEM
            val themePalette = appearance?.themePalette ?: ThemePalette.CLAUDE
            val systemDark = isSystemInDarkTheme()
            val dark = when (themeMode) {
                ThemeMode.SYSTEM -> systemDark
                ThemeMode.LIGHT -> false
                ThemeMode.DARK -> true
            }

            // Keep the status/navigation bar icon colours in step with the in-app theme.
            DisposableEffect(dark) {
                enableEdgeToEdge(
                    statusBarStyle = SystemBarStyle.auto(
                        AndroidColor.TRANSPARENT, AndroidColor.TRANSPARENT
                    ) { dark },
                    navigationBarStyle = SystemBarStyle.auto(
                        AndroidColor.TRANSPARENT, AndroidColor.TRANSPARENT
                    ) { dark }
                )
                onDispose { }
            }

            ResidencyTheme(themeMode = themeMode, palette = themePalette) {
                AppNav(container = container)
            }
        }
    }
}
