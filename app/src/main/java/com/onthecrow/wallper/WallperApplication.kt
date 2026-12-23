package com.onthecrow.wallper

import androidx.hilt.work.HiltWorkerFactory
import androidx.work.Configuration
import android.app.Application
import android.os.Build
import android.os.UserManager
import com.onthecrow.wallper.core.coroutines.ApplicationScopeProvider
import com.onthecrow.wallper.core.diagnostics.LogFile
import com.onthecrow.wallper.diagnostics.DebugFileTree
import com.onthecrow.wallper.diagnostics.ExitReasons
import com.onthecrow.wallper.diagnostics.FileTree
import com.onthecrow.wallper.diagnostics.ReportingTree
import com.onthecrow.wallper.diagnostics.installDiagnostics
import com.onthecrow.wallper.diagnostics.keepCrashes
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

    /** In device-protected storage: the wallpaper logs before the first unlock too. Not moved to another phone. */
    internal val logFile by lazy { LogFile(createDeviceProtectedStorageContext().noBackupFilesDir) }

    override fun onCreate() {
        // Before the graph is made: what breaks there is to be in the log.
        logFile.keepCrashes()
        Timber.plant(if (BuildConfig.DEBUG) DebugFileTree(logFile) else FileTree(logFile))
        val isUnlocked = getSystemService(UserManager::class.java).isUserUnlocked
        Timber.i(
            "Wallper %s (%d) starts on %s %s, API %d%s", BuildConfig.VERSION_NAME, BuildConfig.VERSION_CODE,
            Build.MANUFACTURER, Build.MODEL, Build.VERSION.SDK_INT, if (isUnlocked) "" else ", before the first unlock",
        )
        super.onCreate()

        installDiagnostics(appSettings, scopeProvider.applicationScope)
        Timber.plant(ReportingTree())
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            ExitReasons.reportOnceUnlocked(this)
        }
    }
}
