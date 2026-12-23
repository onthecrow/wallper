@file:OptIn(ExperimentalMaterial3Api::class)

package com.onthecrow.wallper.settings

import android.content.ActivityNotFoundException
import android.os.Build
import android.text.format.Formatter
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CenterAlignedTopAppBar
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import com.onthecrow.wallper.core.designsystem.component.suggest.SuggestState
import com.onthecrow.wallper.core.designsystem.component.suggest.suggest
import com.onthecrow.wallper.core.designsystem.component.suggest.suggestWhen
import androidx.annotation.StringRes
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import com.onthecrow.wallper.core.designsystem.theme.LocalThemeRevealState
import com.onthecrow.wallper.core.model.SeriesSwitch
import com.onthecrow.wallper.core.model.VideoPlayback
import com.onthecrow.wallper.settings.domain.AppSettings
import com.onthecrow.wallper.settings.domain.ThemeMode
import com.onthecrow.wallper.settings.ui.R
import com.onthecrow.wallper.settings.view.AppVersion
import com.onthecrow.wallper.settings.view.ChoiceDialog
import com.onthecrow.wallper.settings.view.ClickableItem
import com.onthecrow.wallper.settings.view.SectionHeader
import com.onthecrow.wallper.settings.view.SignatureFooter
import com.onthecrow.wallper.settings.view.SwitchItem
import com.onthecrow.wallper.settings.view.WallpaperPickerNoticeDialog
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emptyFlow
import timber.log.Timber

@Composable
internal fun SettingsScreen(
    state: SettingsState,
    eventFlow: Flow<SettingsEvent>,
    onEvent: (SettingsEvent) -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val noWallpaperPicker = stringResource(R.string.settings_no_wallpaper_picker)
    val snackbarHostState = remember { SnackbarHostState() }
    // Its own coroutine: a snackbar waits until it is gone, and the screen's other events wouldn't.
    fun CoroutineScope.showMessage(message: String) {
        launch { snackbarHostState.showSnackbar(message, duration = SnackbarDuration.Long) }
    }

    LaunchedEffect(eventFlow) {
        eventFlow.collect { event ->
            when (event) {
                is SettingsEvent.OpenWallpaperPicker -> try {
                    context.startActivity(event.intent())
                } catch (e: ActivityNotFoundException) {
                    Timber.e(e, "The phone listed ${event.picker} and has no screen for it")
                    showMessage(noWallpaperPicker)
                }
                SettingsEvent.OnNoWallpaperPicker -> showMessage(noWallpaperPicker)
                else -> Unit
            }
        }
    }
    // Back from the system wallpaper picker or from anywhere else the wallpaper could have changed.
    LifecycleResumeEffect(Unit) {
        onEvent(SettingsEvent.OnResume)
        onPauseOrDispose { }
    }

    // A plain bar: a large collapsing title only takes the room of the settings.
    val scrollBehavior = TopAppBarDefaults.pinnedScrollBehavior()
    Scaffold(
        modifier = modifier.nestedScroll(scrollBehavior.nestedScrollConnection),
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            CenterAlignedTopAppBar(
                title = { Text(text = stringResource(R.string.settings_title)) },
                navigationIcon = {
                    IconButton(onClick = { onEvent(SettingsEvent.OnBackClick) }) {
                        Icon(
                            painter = painterResource(R.drawable.ic_arrow_back),
                            contentDescription = stringResource(R.string.settings_back),
                        )
                    }
                },
                scrollBehavior = scrollBehavior,
            )
        },
    ) { padding ->
        // At least a screen tall, so the footer sits at the bottom; a longer list scrolls it along.
        BoxWithConstraints(modifier = Modifier.padding(padding)) {
            Column(
                modifier = Modifier
                    .verticalScroll(rememberScrollState())
                    .heightIn(min = maxHeight),
            ) {
                WallpaperItem(
                    isSet = state.isWallpaperSet,
                    hasPicker = state.hasWallpaperPicker,
                    onSetClick = { onEvent(SettingsEvent.OnSetWallpaperClick) },
                )
                // Every wallpaper follows these two, not only videos: they sit with the wallpaper, above the sections.
                SwitchItem(
                    title = stringResource(R.string.settings_scroll_with_pages),
                    summary = stringResource(R.string.settings_scroll_with_pages_summary),
                    checked = state.settings.scrollVideoWithPages,
                    onCheckedChange = { onEvent(SettingsEvent.OnScrollWithPagesChange(it)) },
                )
                SwitchItem(
                    title = stringResource(R.string.settings_save_battery),
                    summary = stringResource(R.string.settings_save_battery_summary),
                    checked = state.settings.pauseVideoToSaveBattery,
                    onCheckedChange = { onEvent(SettingsEvent.OnSaveBatteryChange(it)) },
                )
                VideoSection(state.settings, onEvent)
                ListSection(state.settings, state.storageBytes, onEvent)
                AppearanceSection(state.settings, onEvent)
                PrivacySection(state.settings, onEvent)
                HelpSection(onEvent)
                if (state.isDebugBuild) DebugSection(state.settings, onEvent)
                Spacer(modifier = Modifier.weight(1f))
                SignatureFooter(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 24.dp),
                )
                AppVersion(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 8.dp, bottom = 8.dp),
                )
            }
        }
    }

    val themeReveal = LocalThemeRevealState.current
    val isSystemInDarkTheme = isSystemInDarkTheme()
    when (state.dialog) {
        SettingsDialog.PLAYBACK -> ChoiceDialog(
            title = stringResource(R.string.settings_playback),
            options = VideoPlayback.entries,
            selected = state.settings.videoPlayback,
            label = { stringResource(it.labelRes) },
            description = { stringResource(it.descriptionRes) },
            onSelect = { playback, _ -> onEvent(SettingsEvent.OnPlaybackSelect(playback)) },
            onDismiss = { onEvent(SettingsEvent.OnDialogDismiss) },
        )
        SettingsDialog.THEME -> ChoiceDialog(
            title = stringResource(R.string.settings_theme),
            options = ThemeMode.entries,
            selected = state.settings.theme,
            label = { stringResource(it.labelRes) },
            description = { null },
            onSelect = { theme, pressOnScreen ->
                // The same event closes the dialog and stores the theme (synchronously): the dialog is gone in
                // the frame that brings the new theme, and isn't redrawn in it on its way out.
                themeReveal.reveal(
                    originOnScreen = pressOnScreen,
                    toDarkTheme = theme.isDark(isSystemInDarkTheme),
                ) {
                    onEvent(SettingsEvent.OnThemeSelect(theme))
                }
            },
            onDismiss = { onEvent(SettingsEvent.OnDialogDismiss) },
        )
        SettingsDialog.SERIES_SWITCH -> ChoiceDialog(
            title = stringResource(R.string.settings_series_switch),
            options = SeriesSwitch.entries,
            selected = state.settings.seriesSwitch,
            label = { stringResource(it.labelRes) },
            description = { stringResource(it.descriptionRes) },
            onSelect = { switch, _ -> onEvent(SettingsEvent.OnSeriesSwitchSelect(switch)) },
            onDismiss = { onEvent(SettingsEvent.OnDialogDismiss) },
        )
        null -> Unit
    }
    state.pickerNotice?.let { picker ->
        WallpaperPickerNoticeDialog(
            picker = picker,
            onContinue = { onEvent(SettingsEvent.OnPickerNoticeContinue(picker)) },
            onDismiss = { onEvent(SettingsEvent.OnDialogDismiss) },
        )
    }
}

@Composable
private fun VideoSection(settings: AppSettings, onEvent: (SettingsEvent) -> Unit) {
    SectionHeader(text = stringResource(R.string.settings_section_video))
    ClickableItem(
        title = stringResource(R.string.settings_playback),
        summary = stringResource(settings.videoPlayback.labelRes),
        onClick = { onEvent(SettingsEvent.OnPlaybackClick) },
    )
}

@Composable
private fun ListSection(settings: AppSettings, storageBytes: Long?, onEvent: (SettingsEvent) -> Unit) {
    val context = LocalContext.current
    SectionHeader(text = stringResource(R.string.settings_section_list))
    SwitchItem(
        title = stringResource(R.string.settings_activate_new),
        summary = stringResource(R.string.settings_activate_new_summary),
        checked = settings.activateNewWallpapers,
        onCheckedChange = { onEvent(SettingsEvent.OnActivateNewWallpapersChange(it)) },
    )
    ClickableItem(
        title = stringResource(R.string.settings_storage),
        summary = storageBytes?.let { stringResource(R.string.settings_storage_summary, Formatter.formatShortFileSize(context, it)) }
            ?: stringResource(R.string.settings_storage_counting),
        onClick = { onEvent(SettingsEvent.OnStorageClick) },
        modifier = Modifier.suggest(
            settingsSuggest("settings_storage", R.string.settings_storage, R.string.suggest_storage_text, priority = 1),
        ),
    )
}

@Composable
private fun AppearanceSection(settings: AppSettings, onEvent: (SettingsEvent) -> Unit) {
    SectionHeader(text = stringResource(R.string.settings_section_appearance))
    ClickableItem(
        title = stringResource(R.string.settings_theme),
        summary = stringResource(settings.theme.labelRes),
        onClick = { onEvent(SettingsEvent.OnThemeClick) },
    )
    // The system's colours (Material You) exist from Android 12: from the wallpaper or picked by the user.
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        SwitchItem(
            title = stringResource(R.string.settings_system_colors),
            summary = stringResource(R.string.settings_system_colors_summary),
            checked = settings.dynamicColor,
            onCheckedChange = { onEvent(SettingsEvent.OnDynamicColorChange(it)) },
        )
    }
}

@Composable
private fun HelpSection(onEvent: (SettingsEvent) -> Unit) {
    SectionHeader(text = stringResource(R.string.settings_section_help))
    ClickableItem(
        title = stringResource(R.string.settings_feedback),
        summary = stringResource(R.string.settings_feedback_summary),
        onClick = { onEvent(SettingsEvent.OnFeedbackClick) },
        modifier = Modifier.suggest(
            settingsSuggest("settings_feedback", R.string.settings_feedback, R.string.suggest_feedback_text, priority = 0),
        ),
    )
}

/**
 * A suggest of one of the settings' rows. They come one after another from the top ([priority]) as soon as the
 * screen opens, each row scrolled to in its turn, not as the user happens on them.
 */
@Composable
private fun settingsSuggest(key: String, @StringRes title: Int, @StringRes text: Int, priority: Int) = SuggestState(
    key = key,
    title = stringResource(title),
    text = stringResource(text),
    priority = priority,
    bringsIntoView = true,
)

/** What is only tried out, in a debuggable build: nothing here is translated. */
@Composable
private fun DebugSection(settings: AppSettings, onEvent: (SettingsEvent) -> Unit) {
    SectionHeader(text = stringResource(R.string.settings_section_debug))
    ClickableItem(
        title = stringResource(R.string.settings_series_switch),
        summary = stringResource(settings.seriesSwitch.labelRes),
        onClick = { onEvent(SettingsEvent.OnSeriesSwitchClick) },
    )
}

@Composable
private fun PrivacySection(settings: AppSettings, onEvent: (SettingsEvent) -> Unit) {
    SectionHeader(text = stringResource(R.string.settings_section_privacy))
    SwitchItem(
        title = stringResource(R.string.settings_share_data),
        summary = stringResource(R.string.settings_share_data_summary),
        checked = settings.shareUsageAndCrashData,
        onCheckedChange = { onEvent(SettingsEvent.OnShareUsageAndCrashDataChange(it)) },
    )
    val uriHandler = LocalUriHandler.current
    ClickableItem(
        title = stringResource(R.string.settings_privacy_policy),
        summary = stringResource(R.string.settings_privacy_policy_summary),
        onClick = {
            runCatching { uriHandler.openUri(PRIVACY_POLICY_URL) }
                .onFailure { Timber.w(it, "Can't open %s", PRIVACY_POLICY_URL) }
        },
    )
}

/** docs/privacy-policy.html, served by GitHub Pages from main. */
private const val PRIVACY_POLICY_URL = "https://onthecrow.github.io/wallper/privacy-policy.html"

private val VideoPlayback.labelRes: Int
    get() = when (this) {
        VideoPlayback.LOOP -> R.string.settings_playback_loop
        VideoPlayback.RESTART -> R.string.settings_playback_restart
        VideoPlayback.ONCE -> R.string.settings_playback_once
    }

private val VideoPlayback.descriptionRes: Int
    get() = when (this) {
        VideoPlayback.LOOP -> R.string.settings_playback_loop_description
        VideoPlayback.RESTART -> R.string.settings_playback_restart_description
        VideoPlayback.ONCE -> R.string.settings_playback_once_description
    }

private val SeriesSwitch.labelRes: Int
    get() = when (this) {
        SeriesSwitch.CUT -> R.string.settings_series_switch_cut
        SeriesSwitch.SHARED_GL -> R.string.settings_series_switch_shared_gl
        SeriesSwitch.WARM_ENGINES -> R.string.settings_series_switch_warm_engines
    }

private val SeriesSwitch.descriptionRes: Int
    get() = when (this) {
        SeriesSwitch.CUT -> R.string.settings_series_switch_cut_description
        SeriesSwitch.SHARED_GL -> R.string.settings_series_switch_shared_gl_description
        SeriesSwitch.WARM_ENGINES -> R.string.settings_series_switch_warm_engines_description
    }

private val ThemeMode.labelRes: Int
    get() = when (this) {
        ThemeMode.SYSTEM -> R.string.settings_theme_system
        ThemeMode.LIGHT -> R.string.settings_theme_light
        ThemeMode.DARK -> R.string.settings_theme_dark
    }

/**
 * Whether Wallper is the wallpaper, with Set while it isn't. A phone with no system screen for Set to open
 * ([hasPicker] false: a Motorola Edge 50 Fusion had none, in 3.0) gets no button that would only say so: the
 * row says where to set Wallper instead.
 */
@Composable
private fun WallpaperItem(isSet: Boolean?, hasPicker: Boolean, onSetClick: () -> Unit) {
    val setElsewhere = isSet == false && !hasPicker
    val suggest = settingsSuggest("settings_set", R.string.settings_wallpaper, R.string.suggest_set_text, priority = 2)
    ListItem(
        // Only while there is something to press here.
        modifier = Modifier.suggestWhen(suggest) { isSet == false && hasPicker },
        headlineContent = { Text(text = stringResource(R.string.settings_wallpaper)) },
        supportingContent = if (setElsewhere) {
            { Text(text = stringResource(R.string.settings_wallpaper_no_picker)) }
        } else {
            null
        },
        // Nothing to show there, and the caption takes the row's width.
        trailingContent = if (setElsewhere) {
            null
        } else {
            { WallpaperStatus(isSet = isSet, canSet = hasPicker, onSetClick = onSetClick) }
        },
    )
}

/**
 * A loader while the first check runs, then the Set button (when there is a screen for it, [canSet]) or
 * «All set». Every state stays in the layout and only fades, so the slot is as wide as the widest one and the
 * text beside it never reflows.
 */
@Composable
private fun WallpaperStatus(isSet: Boolean?, canSet: Boolean, onSetClick: () -> Unit) {
    // A check that answers at once shows no loader: it would only flash.
    var isLoaderDue by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        delay(LOADER_DELAY_MS)
        isLoaderDue = true
    }

    Box(contentAlignment = Alignment.Center) {
        FadeSlot(visible = isSet == false && canSet) {
            Button(
                // Hidden, it still takes touches: they do nothing.
                onClick = { if (isSet == false && canSet) onSetClick() },
                contentPadding = ButtonDefaults.ButtonWithIconContentPadding,
            ) {
                Icon(
                    painter = painterResource(R.drawable.ic_power),
                    contentDescription = null,
                    modifier = Modifier.size(ButtonDefaults.IconSize),
                )
                Spacer(modifier = Modifier.size(ButtonDefaults.IconSpacing))
                Text(text = stringResource(R.string.settings_wallpaper_set_button))
            }
        }
        FadeSlot(visible = isSet == true) {
            AllSet()
        }
        FadeSlot(visible = isSet == null && isLoaderDue) {
            val description = stringResource(R.string.settings_wallpaper_checking)
            CircularProgressIndicator(
                modifier = Modifier
                    .size(24.dp)
                    .semantics { contentDescription = description },
                strokeWidth = 3.dp,
            )
        }
    }
}

@Composable
private fun AllSet() {
    // Material palette greens, readable on the theme's surface.
    val color = if (MaterialTheme.colorScheme.surface.luminance() < 0.5f) Green300 else Green800
    Row(verticalAlignment = Alignment.CenterVertically) {
        Icon(
            painter = painterResource(R.drawable.ic_check),
            tint = color,
            contentDescription = null,
            modifier = Modifier.size(ButtonDefaults.IconSize),
        )
        Spacer(modifier = Modifier.size(ButtonDefaults.IconSpacing))
        Text(
            text = stringResource(R.string.settings_wallpaper_all_set),
            color = color,
            style = MaterialTheme.typography.labelLarge,
        )
    }
}

/** Fades and slightly scales [content] in and out; hidden, it keeps its place but leaves accessibility. */
@Composable
private fun FadeSlot(visible: Boolean, content: @Composable () -> Unit) {
    val progress by animateFloatAsState(
        targetValue = if (visible) 1f else 0f,
        animationSpec = tween(FADE_MS),
        label = "status fade",
    )
    Box(
        modifier = Modifier
            .graphicsLayer {
                alpha = progress
                val scale = HIDDEN_SCALE + (1f - HIDDEN_SCALE) * progress
                scaleX = scale
                scaleY = scale
            }
            .then(if (visible) Modifier else Modifier.clearAndSetSemantics { }),
        contentAlignment = Alignment.Center,
    ) {
        content()
    }
}

/** Appended to the package name; the FileProvider in this module's manifest has the same authority. */
private const val LOADER_DELAY_MS = 150L
private const val FADE_MS = 220
private const val HIDDEN_SCALE = 0.9f
private val Green300 = Color(0xFF81C784)
private val Green800 = Color(0xFF2E7D32)

@Preview
@Composable
private fun SettingsScreenCheckingPreview() {
    SettingsScreen(
        state = SettingsState(isWallpaperSet = null),
        eventFlow = emptyFlow(),
        onEvent = {},
    )
}

@Preview
@Composable
private fun SettingsScreenNotSetPreview() {
    SettingsScreen(
        state = SettingsState(isWallpaperSet = false),
        eventFlow = emptyFlow(),
        onEvent = {},
    )
}

@Preview
@Composable
private fun SettingsScreenNoPickerPreview() {
    SettingsScreen(
        state = SettingsState(isWallpaperSet = false, hasWallpaperPicker = false),
        eventFlow = emptyFlow(),
        onEvent = {},
    )
}

@Preview
@Composable
private fun SettingsScreenSetPreview() {
    SettingsScreen(
        state = SettingsState(isWallpaperSet = true),
        eventFlow = emptyFlow(),
        onEvent = {},
    )
}
