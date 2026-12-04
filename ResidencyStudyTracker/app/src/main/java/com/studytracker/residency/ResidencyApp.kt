package com.studytracker.residency

import android.app.Application
import com.studytracker.residency.data.AppContainer

/**
 * Application class. Owns the manual dependency container (no Hilt).
 * Anything that needs the container outside the UI (workers, receivers) can use
 * `(context.applicationContext as ResidencyApp).container`.
 */
class ResidencyApp : Application() {

    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
    }
}
