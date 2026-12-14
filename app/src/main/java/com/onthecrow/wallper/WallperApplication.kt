package com.onthecrow.wallper

import androidx.hilt.work.HiltWorkerFactory
import androidx.work.Configuration
import android.app.Application
import android.os.Build
import com.onthecrow.wallper.core.coroutines.ApplicationScopeProvider
import com.onthecrow.wallper.diagnostics.ExitReasons
import com.onthecrow.wallper.diagnostics.ReportingTree
import com.onthecrow.wallper.diagnostics.installDiagnostics
import com.onthecrow.wallper.settings.domain.AppSettingsSource
import dagger.hilt.android.HiltAndroidApp
import timber.log.Timber
import javax.inject.Inject

@HiltAndroidApp
class WallperApplication : Application(), Configuration.Provider {

    @Inject
    lateinit var appSettings: AppSettingsSource

    @Inject
    lateinit var scopeProvider: ApplicationScopeProvider

    @Inject
    lateinit var workerFactory: HiltWorkerFactory

    /** WorkManager starts when first asked (the catalog's downloads), never with the app; see the manifest. */
    override val workManagerConfiguration: Configuration
        get() = Configuration.Builder().setWorkerFactory(workerFactory).build()

    override fun onCreate() {
        super.onCreate()

        installDiagnostics(appSettings, scopeProvider.applicationScope)
        Timber.plant(ReportingTree())
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            ExitReasons.reportOnceUnlocked(this)
        }
    }
}
