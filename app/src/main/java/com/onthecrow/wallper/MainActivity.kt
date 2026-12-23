package com.onthecrow.wallper

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.lifecycle.lifecycleScope
import androidx.profileinstaller.ProfileInstaller
import com.onthecrow.wallper.core.designsystem.component.suggest.SuggestHost
import com.onthecrow.wallper.core.designsystem.theme.ThemeRevealHost
import com.onthecrow.wallper.core.designsystem.theme.WallperTheme
import com.onthecrow.wallper.core.designsystem.theme.rememberThemeRevealState
import com.onthecrow.wallper.core.navigation.NavigationProvider
import com.onthecrow.wallper.diagnostics.copyToExternal
import com.onthecrow.wallper.settings.domain.AppSettingsSource
import com.onthecrow.wallper.splash.SplashScreenDelegate
import com.onthecrow.wallper.splash.SplashScreenDelegateImpl
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import timber.log.Timber
import javax.inject.Inject

@AndroidEntryPoint
class MainActivity : ComponentActivity(), SplashScreenDelegate by SplashScreenDelegateImpl() {

    @Inject
    lateinit var navigationProvider: NavigationProvider

    @Inject
    lateinit var appSettings: AppSettingsSource

    private val suggestMemory by lazy { SuggestPrefs(applicationContext) }

    override fun onCreate(savedInstanceState: Bundle?) {
        installSplash()
        super.onCreate(savedInstanceState)
        if (BuildConfig.DEBUG) {
            lifecycleScope.launch(Dispatchers.IO) {
                runCatching { (application as WallperApplication).logFile.copyToExternal(this@MainActivity) }
                    .onFailure { Timber.w(it, "Can't copy the log") }
            }
        }
        // The Baseline Profile of a build the Play Store didn't install (it compiles the profile on install itself):
        // put where the system compiles it from once the phone is idle; once per install, and a while after the
        // start, out of its way. Not at the process' start, ProfileInstaller's own way: the process also starts in
        // direct boot for the wallpaper, and ProfileInstaller keeps a note in credential-encrypted storage. The
        // activity runs only once the user has unlocked.
        if (savedInstanceState == null) {
            lifecycleScope.launch(Dispatchers.IO) {
                delay(PROFILE_INSTALL_DELAY_MS)
                ProfileInstaller.writeProfile(this@MainActivity)
            }
        }
        setContent {
            // The store has read the settings before the first frame: the app is never drawn in a guessed theme
            // that the stored one would then replace without the reveal.
            val settings by appSettings.settings.collectAsState()
            val darkTheme = settings.theme.isDark(isSystemInDarkTheme())
            val themeReveal = rememberThemeRevealState()
            WallperTheme(
                darkTheme = darkTheme,
                dynamicColor = settings.dynamicColor,
                // The system bars keep the old theme until the reveal has uncovered the whole screen.
                systemBarsDarkTheme = themeReveal.outgoingDarkTheme ?: darkTheme,
            ) {
                ThemeRevealHost(
                    darkTheme = darkTheme,
                    modifier = Modifier.fillMaxSize(),
                    state = themeReveal,
                ) {
                    // Opaque, so the old theme's snapshot never shows the window's background through.
                    Box(modifier = Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
                        // Around every screen: a suggest dims the whole app but its element.
                        SuggestHost(memory = suggestMemory, modifier = Modifier.fillMaxSize()) {
                            navigationProvider.Navigation(Modifier.fillMaxSize())
                        }
                    }
                }
            }
        }
    }

    override fun onStart() {
        super.onStart()
        Timber.i("The app is on the screen")
    }

    override fun onStop() {
        super.onStop()
        Timber.i("The app left the screen")
    }

    private companion object {
        /** As long as ProfileInstaller's own initializer waits after the first frame. */
        const val PROFILE_INSTALL_DELAY_MS = 5_000L
    }
}
