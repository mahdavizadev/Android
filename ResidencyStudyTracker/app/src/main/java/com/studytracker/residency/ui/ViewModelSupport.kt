package com.studytracker.residency.ui

import androidx.compose.runtime.Composable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.studytracker.residency.data.AppContainer

/**
 * The app's ViewModel factory approach (no Hilt): ViewModels take the [AppContainer] in their
 * constructor and are created through this helper. The ViewModel is scoped to the current
 * navigation back stack entry, so tab state survives tab switches.
 *
 * Usage: `val vm = appViewModel(container) { TodayViewModel(it) }`
 */
@Composable
inline fun <reified VM : ViewModel> appViewModel(
    container: AppContainer,
    crossinline create: (AppContainer) -> VM
): VM = viewModel(
    factory = viewModelFactory {
        initializer<VM> { create(container) }
    }
)
