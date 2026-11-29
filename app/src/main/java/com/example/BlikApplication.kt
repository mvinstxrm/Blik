package com.example

import android.app.Application
import app.blik.core.data.BlikAppContainer
import app.blik.core.data.DisappearingMessageWorker
import app.blik.feature.settings.SettingsViewModel
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

class BlikApplication : Application() {
    private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.Main)

    override fun onCreate() {
        super.onCreate()
        val container = BlikAppContainer.init(
            context = this,
            firestoreDatabaseId = getString(R.string.firestore_database_id),
        )
        DisappearingMessageWorker.schedule(this)

        appScope.launch {
            val prefs = container.preferencesStore.preferences.first()
            SettingsViewModel.applyLauncherIconAlias(this@BlikApplication, prefs.iconVariant)
        }
    }
}
