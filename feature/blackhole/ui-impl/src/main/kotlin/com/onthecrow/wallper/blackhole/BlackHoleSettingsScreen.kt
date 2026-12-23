@file:OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3Api::class)

package com.onthecrow.wallper.blackhole

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.CenterAlignedTopAppBar
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.onthecrow.wallper.blackhole.gl.BlackHolePreview
import com.onthecrow.wallper.blackhole.gl.DragMode
import com.onthecrow.wallper.blackhole.model.PictureLayer
import com.onthecrow.wallper.blackhole.model.SettingsSlider
import com.onthecrow.wallper.blackhole.physics.BlackHoleSettings
import com.onthecrow.wallper.blackhole.physics.QualitySetting
import com.onthecrow.wallper.blackhole.physics.effectiveRenderScale
import com.onthecrow.wallper.blackhole.ui.R
import com.onthecrow.wallper.blackhole.view.PreviewStats
import com.onthecrow.wallper.blackhole.view.SectionTitle
import com.onthecrow.wallper.blackhole.view.SliderRow
import com.onthecrow.wallper.core.designsystem.component.ChoiceRow
import com.onthecrow.wallper.core.designsystem.component.EditorListButton
import com.onthecrow.wallper.core.designsystem.component.LeaveWithoutSavingDialog
import com.onthecrow.wallper.core.designsystem.component.SaveBar
import com.onthecrow.wallper.core.designsystem.component.SwitchRow
import com.onthecrow.wallper.core.designsystem.component.phoneframe.PhoneFramedScreen
import com.onthecrow.wallper.core.designsystem.component.phoneframe.rememberScreenAspectRatio
import com.onthecrow.wallper.core.designsystem.component.phoneframe.rememberScreenSize
import com.onthecrow.wallper.editor.EditorHost
import com.onthecrow.wallper.core.designsystem.R as DesignR
import kotlin.math.roundToInt

/**
 * The black hole as it looks on the wallpaper, in the phone's frame, and Save below it: there is nothing to set. A
 * drag turns the camera for as long as the finger is down. The bar of a debuggable build has a gear, which opens all
 * there is to tune under the frame ([SettingsList]): a draft until it is saved.
 *
 * In the editor ([host]) the bar has its list and Save is its save of everything; with several wallpapers open
 * there, leaving is the editor's too.
 */
@Composable
internal fun BlackHoleSettingsScreen(
    state: BlackHoleSettingsState,
    onEvent: (BlackHoleSettingsEvent) -> Unit,
    modifier: Modifier = Modifier,
    host: EditorHost? = null,
) {
    val leavesWithEditor = host?.isBatch == true
    val onCloseClick = { if (leavesWithEditor) host.onCloseClick() else onEvent(BlackHoleSettingsEvent.OnCloseClick) }
    // Alone, back with changes asks first; without any it just leaves.
    BackHandler(enabled = !leavesWithEditor && state.hasChanges) { onEvent(BlackHoleSettingsEvent.OnCloseClick) }
    if (state.asksLeave) {
        LeaveWithoutSavingDialog(
            text = stringResource(DesignR.string.leave_without_saving_text),
            onConfirm = { onEvent(BlackHoleSettingsEvent.OnLeaveConfirm) },
            onDismiss = { onEvent(BlackHoleSettingsEvent.OnLeaveDismiss) },
        )
    }

    Scaffold(
        modifier = modifier,
        topBar = {
            SettingsBar(
                onCloseClick = onCloseClick,
                onDebugClick = { onEvent(BlackHoleSettingsEvent.OnPanelToggle) }.takeIf { state.isDebugAvailable },
                showsDebug = state.isPanelExpanded,
                onListClick = host?.takeIf { it.hasList }?.let { it::onListClick },
            )
        },
    ) { padding ->
        BoxWithConstraints(Modifier.fillMaxSize().padding(padding)) {
            val mostOfSettings = maxHeight * SETTINGS_HEIGHT_FRACTION
            Column(Modifier.fillMaxSize()) {
                PhoneFramedScreen(
                    aspectRatio = rememberScreenAspectRatio(),
                    modifier = Modifier.fillMaxWidth().weight(1f),
                ) {
                    BlackHolePreview(
                        config = state.toPreviewConfig(),
                        dragMode = DragMode.ORBIT,
                        followsGyroscope = state.settings.gyroEnabled,
                        onStats = { fps, gpuMs -> onEvent(BlackHoleSettingsEvent.OnFrameStats(fps, gpuMs)) },
                        onFailure = { onEvent(BlackHoleSettingsEvent.OnRenderFailure(it)) },
                        drawnSize = rememberScreenSize(),
                        modifier = Modifier.fillMaxSize(),
                    )
                }
                if (state.isPanelExpanded) {
                    DebugStats(state, Modifier.padding(horizontal = 16.dp))
                    // Only what the list shows goes in: the frame stats change every second and must not recompose it.
                    val settings = state.settings
                    val isAdvancedExpanded = state.isAdvancedExpanded
                    val isTimeFrozen = state.isTimeFrozen
                    Column(
                        Modifier
                            .heightIn(max = mostOfSettings)
                            .verticalScroll(rememberScrollState())
                            .padding(horizontal = 16.dp),
                    ) {
                        SettingsList(settings, isAdvancedExpanded, isTimeFrozen, onEvent)
                    }
                }
                SaveBar(
                    // The editor saves all it has open; alone, the draft is stored and the screen closes.
                    onSaveClick = { host?.onSaveClick() ?: onEvent(BlackHoleSettingsEvent.OnSaveClick(state.settings)) },
                    canSave = host?.canSave ?: true,
                )
            }
        }
    }
}

@Composable
private fun SettingsBar(onCloseClick: () -> Unit, onDebugClick: (() -> Unit)?, showsDebug: Boolean, onListClick: (() -> Unit)?) {
    CenterAlignedTopAppBar(
        title = { Text(stringResource(R.string.black_hole_settings_title)) },
        navigationIcon = {
            IconButton(onClick = onCloseClick) {
                Icon(painter = painterResource(DesignR.drawable.ic_arrow_back), contentDescription = stringResource(DesignR.string.back))
            }
        },
        actions = {
            if (onDebugClick != null) {
                IconButton(onClick = onDebugClick) {
                    Icon(
                        painter = painterResource(DesignR.drawable.ic_settings),
                        contentDescription = stringResource(R.string.black_hole_settings_debug),
                        tint = if (showsDebug) MaterialTheme.colorScheme.primary else LocalContentColor.current,
                    )
                }
            }
            if (onListClick != null) EditorListButton(onClick = onListClick)
        },
    )
}

@Composable
private fun DebugStats(state: BlackHoleSettingsState, modifier: Modifier = Modifier) {
    PreviewStats(
        fps = state.fps,
        gpuMs = state.gpuMs,
        quality = state.quality,
        renderScale = state.quality.effectiveRenderScale(state.params.frames),
        isTablesLoading = state.isTablesLoading,
        tablesError = state.tablesError,
        renderFailure = state.renderFailure,
        modifier = modifier,
    )
}

/** All there is to tune. What was changed most comes first; the rest waits under Advanced. */
@Composable
private fun ColumnScope.SettingsList(
    settings: BlackHoleSettings,
    isAdvancedExpanded: Boolean,
    isTimeFrozen: Boolean,
    onEvent: (BlackHoleSettingsEvent) -> Unit,
) {
    BasicSettings(settings, onEvent)
    HorizontalDivider(modifier = Modifier.padding(top = 16.dp))
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onEvent(BlackHoleSettingsEvent.OnAdvancedToggle) }
            .padding(vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = stringResource(R.string.black_hole_advanced),
            style = MaterialTheme.typography.titleSmall,
            modifier = Modifier.weight(1f),
        )
        Text(
            text = stringResource(if (isAdvancedExpanded) R.string.black_hole_debug_hide else R.string.black_hole_debug_show),
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.primary,
        )
    }
    AnimatedVisibility(visible = isAdvancedExpanded) {
        Column {
            AdvancedSettings(settings, isTimeFrozen, onEvent)
        }
    }

    HorizontalDivider(modifier = Modifier.padding(vertical = 16.dp))
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End),
    ) {
        TextButton(onClick = { onEvent(BlackHoleSettingsEvent.OnResetClick) }) {
            Text(text = stringResource(R.string.black_hole_reset))
        }
        Button(onClick = { onEvent(BlackHoleSettingsEvent.OnDebugClick) }) {
            Text(text = stringResource(R.string.black_hole_debug_renderer))
        }
    }
}

/** Quality, how the picture moves with the phone, and the few looks people tune first. */
@Composable
private fun BasicSettings(settings: BlackHoleSettings, onEvent: (BlackHoleSettingsEvent) -> Unit) {
    SectionTitle(stringResource(R.string.black_hole_quality))
    ChoiceRow(
        options = QualitySetting.entries,
        selected = settings.quality,
        label = { it.label() },
        onSelect = { onEvent(BlackHoleSettingsEvent.OnQualityChange(it)) },
    )
    SettingsSliderRow(
        slider = SettingsSlider.RENDER_SCALE,
        label = stringResource(R.string.black_hole_render_scale, (settings.renderScale * 100).roundToInt()),
        supportingText = stringResource(R.string.black_hole_render_scale_hint),
        settings = settings,
        onEvent = onEvent,
    )
    SwitchRow(
        text = stringResource(R.string.black_hole_optimized),
        supportingText = stringResource(R.string.black_hole_optimized_hint),
        checked = settings.optimizedRendering,
        onCheckedChange = { onEvent(BlackHoleSettingsEvent.OnOptimizedRenderingToggle(it)) },
    )

    SectionTitle(stringResource(R.string.black_hole_motion))
    SwitchRow(
        text = stringResource(R.string.black_hole_gyroscope),
        supportingText = stringResource(R.string.black_hole_gyroscope_hint),
        checked = settings.gyroEnabled,
        onCheckedChange = { onEvent(BlackHoleSettingsEvent.OnGyroToggle(it)) },
    )
    SettingsSliderRow(
        slider = SettingsSlider.GYRO_SENSITIVITY,
        label = stringResource(R.string.black_hole_gyro_sensitivity, settings.gyroSensitivity),
        supportingText = stringResource(R.string.black_hole_gyro_sensitivity_hint),
        settings = settings,
        onEvent = onEvent,
        enabled = settings.gyroEnabled,
    )
    SwitchRow(
        text = stringResource(R.string.black_hole_launcher),
        supportingText = stringResource(R.string.black_hole_launcher_hint),
        checked = settings.launcherEnabled,
        onCheckedChange = { onEvent(BlackHoleSettingsEvent.OnLauncherToggle(it)) },
    )

    SectionTitle(stringResource(R.string.black_hole_picture))
    SettingsSliderRow(
        slider = SettingsSlider.DISK_SPEED,
        label = stringResource(R.string.black_hole_disk_speed, settings.diskSpeed),
        supportingText = stringResource(R.string.black_hole_disk_speed_hint),
        settings = settings,
        onEvent = onEvent,
    )
    SettingsSliderRow(
        slider = SettingsSlider.ELEVATION,
        label = stringResource(R.string.black_hole_elevation, settings.elevationDeg),
        supportingText = stringResource(R.string.black_hole_elevation_hint),
        settings = settings,
        onEvent = onEvent,
    )
    SettingsSliderRow(
        slider = SettingsSlider.EXPOSURE,
        label = stringResource(R.string.black_hole_exposure, settings.exposure),
        settings = settings,
        onEvent = onEvent,
    )
    SettingsSliderRow(
        slider = SettingsSlider.STAR_COUNT,
        label = stringResource(R.string.black_hole_star_count, settings.starCount),
        settings = settings,
        onEvent = onEvent,
    )
    SettingsSliderRow(
        slider = SettingsSlider.STAR_BRIGHTNESS,
        label = stringResource(R.string.black_hole_star_brightness, settings.starBrightness),
        supportingText = stringResource(R.string.black_hole_star_brightness_hint),
        settings = settings,
        onEvent = onEvent,
    )
    OutlinedButton(onClick = { onEvent(BlackHoleSettingsEvent.OnShuffleStarsClick) }) {
        Text(text = stringResource(R.string.black_hole_shuffle_stars))
    }
}

@Composable
private fun ColumnScope.AdvancedSettings(
    settings: BlackHoleSettings,
    isTimeFrozen: Boolean,
    onEvent: (BlackHoleSettingsEvent) -> Unit,
) {
    SectionTitle(stringResource(R.string.black_hole_motion))
    SwitchRow(
        text = stringResource(R.string.black_hole_zoom_out),
        supportingText = stringResource(R.string.black_hole_zoom_out_hint),
        checked = settings.zoomOutEnabled,
        onCheckedChange = { onEvent(BlackHoleSettingsEvent.OnZoomOutToggle(it)) },
    )
    SwitchRow(
        text = stringResource(R.string.black_hole_orbit),
        checked = settings.orbitEnabled,
        onCheckedChange = { onEvent(BlackHoleSettingsEvent.OnOrbitToggle(it)) },
    )
    SettingsSliderRow(
        slider = SettingsSlider.ORBIT_PERIOD,
        label = stringResource(R.string.black_hole_orbit_period, settings.orbitPeriodSec.roundToInt()),
        settings = settings,
        onEvent = onEvent,
        enabled = settings.orbitEnabled,
    )
    ResponseRows(settings, onEvent)

    SectionTitle(stringResource(R.string.black_hole_camera))
    SettingsSliderRow(
        slider = SettingsSlider.DISK_ROLL,
        label = stringResource(R.string.black_hole_disk_roll, settings.diskRollDeg),
        settings = settings,
        onEvent = onEvent,
    )
    SettingsSliderRow(
        slider = SettingsSlider.DISTANCE,
        label = stringResource(R.string.black_hole_distance, settings.cameraDistance),
        supportingText = stringResource(R.string.black_hole_distance_hint),
        settings = settings,
        onEvent = onEvent,
    )
    SettingsSliderRow(
        slider = SettingsSlider.FOV,
        label = stringResource(R.string.black_hole_fov, settings.fovDeg),
        supportingText = stringResource(R.string.black_hole_fov_hint),
        settings = settings,
        onEvent = onEvent,
    )

    SectionTitle(stringResource(R.string.black_hole_picture))
    LensRows(settings, onEvent)
    SettingsSliderRow(
        slider = SettingsSlider.DISK_BRIGHTNESS,
        label = stringResource(R.string.black_hole_disk_brightness, settings.diskBrightness),
        settings = settings,
        onEvent = onEvent,
    )
    SettingsSliderRow(
        slider = SettingsSlider.DISK_OPACITY,
        label = stringResource(R.string.black_hole_disk_opacity, settings.diskOpacity),
        settings = settings,
        onEvent = onEvent,
    )
    SwitchRow(
        text = stringResource(R.string.black_hole_disk_opacity_falloff),
        supportingText = stringResource(R.string.black_hole_disk_opacity_falloff_hint),
        checked = settings.diskOpacityFalloff,
        onCheckedChange = { onEvent(BlackHoleSettingsEvent.OnOpacityFalloffToggle(it)) },
    )
    SettingsSliderRow(
        slider = SettingsSlider.BLOOM_INTENSITY,
        label = stringResource(R.string.black_hole_bloom_intensity, settings.bloomIntensity),
        settings = settings,
        onEvent = onEvent,
    )
    SettingsSliderRow(
        slider = SettingsSlider.STAR_SHARPNESS,
        label = stringResource(R.string.black_hole_star_sharpness, SettingsSlider.STAR_SHARPNESS.value(settings) * 100),
        supportingText = stringResource(R.string.black_hole_star_sharpness_hint),
        settings = settings,
        onEvent = onEvent,
    )
    SettingsSliderRow(
        slider = SettingsSlider.STAR_SIZE,
        label = stringResource(R.string.black_hole_star_size, settings.starSizePx),
        supportingText = stringResource(R.string.black_hole_star_size_hint),
        settings = settings,
        onEvent = onEvent,
    )
    SettingsSliderRow(
        slider = SettingsSlider.STAR_WIDENING,
        label = stringResource(R.string.black_hole_star_widening, settings.starWidening),
        supportingText = stringResource(R.string.black_hole_star_widening_hint),
        settings = settings,
        onEvent = onEvent,
    )
    SwitchRow(
        text = stringResource(R.string.black_hole_doppler),
        supportingText = stringResource(R.string.black_hole_doppler_hint),
        checked = settings.dopplerEnabled,
        onCheckedChange = { onEvent(BlackHoleSettingsEvent.OnDopplerToggle(it)) },
    )
    SettingsSliderRow(
        slider = SettingsSlider.DOPPLER_STRENGTH,
        label = stringResource(R.string.black_hole_doppler_strength, settings.dopplerStrength),
        settings = settings,
        onEvent = onEvent,
        enabled = settings.dopplerEnabled,
    )

    SectionTitle(stringResource(R.string.black_hole_layers))
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        PictureLayer.entries.forEach { layer ->
            val isOn = layer.isOn(settings)
            FilterChip(
                selected = isOn,
                onClick = { onEvent(BlackHoleSettingsEvent.OnLayerToggle(layer, !isOn)) },
                label = { Text(text = layer.label()) },
            )
        }
        FilterChip(
            selected = isTimeFrozen,
            onClick = { onEvent(BlackHoleSettingsEvent.OnFreezeTimeToggle(!isTimeFrozen)) },
            label = { Text(text = stringResource(R.string.black_hole_freeze_preview)) },
        )
    }

    SectionTitle(stringResource(R.string.black_hole_idle_fps))
    ChoiceRow(
        options = BlackHoleSettings.IDLE_FPS_OPTIONS,
        selected = settings.idleFps,
        label = { stringResource(R.string.black_hole_fps, it) },
        onSelect = { onEvent(BlackHoleSettingsEvent.OnIdleFpsChange(it)) },
    )
}

/** The state follows the drag; the store gets the value on release. */
@Composable
private fun SettingsSliderRow(
    slider: SettingsSlider,
    label: String,
    settings: BlackHoleSettings,
    onEvent: (BlackHoleSettingsEvent) -> Unit,
    enabled: Boolean = true,
    supportingText: String? = null,
) {
    SliderRow(
        label = label,
        supportingText = supportingText,
        value = slider.value(settings),
        range = slider.range,
        enabled = enabled,
        onValueChange = { onEvent(BlackHoleSettingsEvent.OnSliderChange(slider, it)) },
        onValueChangeFinished = { onEvent(BlackHoleSettingsEvent.OnSliderChangeFinished(slider)) },
    )
}

/** The lens on the sky: physical while the switch is off, shaped by the three sliders under it when on. */
@Composable
private fun ColumnScope.LensRows(settings: BlackHoleSettings, onEvent: (BlackHoleSettingsEvent) -> Unit) {
    SwitchRow(
        text = stringResource(R.string.black_hole_lens_custom),
        supportingText = stringResource(R.string.black_hole_lens_custom_hint),
        checked = settings.lensCustom,
        onCheckedChange = { onEvent(BlackHoleSettingsEvent.OnLensCustomToggle(it)) },
    )
    AnimatedVisibility(visible = settings.lensCustom) {
        Column {
            SettingsSliderRow(
                slider = SettingsSlider.LENS_STRENGTH,
                label = stringResource(R.string.black_hole_lens_strength, settings.lensStrength),
                supportingText = stringResource(R.string.black_hole_lens_strength_hint),
                settings = settings,
                onEvent = onEvent,
            )
            SettingsSliderRow(
                slider = SettingsSlider.LENS_FADE_START,
                label = stringResource(R.string.black_hole_lens_fade_start, settings.lensFadeStart),
                supportingText = stringResource(R.string.black_hole_lens_fade_start_hint),
                settings = settings,
                onEvent = onEvent,
            )
            val endsNowhere = settings.lensFadeEnd >= BlackHoleSettings.LENS_FADE_RANGE.endInclusive
            SettingsSliderRow(
                slider = SettingsSlider.LENS_FADE_END,
                label = if (endsNowhere) {
                    stringResource(R.string.black_hole_lens_fade_end_none)
                } else {
                    stringResource(R.string.black_hole_lens_fade_end, settings.lensFadeEnd)
                },
                supportingText = stringResource(R.string.black_hole_lens_fade_end_hint),
                settings = settings,
                onEvent = onEvent,
            )
        }
    }
}

/** How the camera answers the gyroscope and the launcher, and the recoil of the hole; the strength is basic. */
@Composable
private fun ResponseRows(settings: BlackHoleSettings, onEvent: (BlackHoleSettingsEvent) -> Unit) {
    SettingsSliderRow(
        slider = SettingsSlider.GYRO_SMOOTHING,
        label = stringResource(R.string.black_hole_gyro_smoothing, settings.gyroSmoothing * 100),
        supportingText = stringResource(R.string.black_hole_gyro_smoothing_hint),
        settings = settings,
        onEvent = onEvent,
        enabled = settings.gyroEnabled,
    )
    SettingsSliderRow(
        slider = SettingsSlider.LAUNCHER_ANGLE,
        label = stringResource(R.string.black_hole_launcher_angle, settings.launcherAngleDeg),
        supportingText = stringResource(R.string.black_hole_launcher_angle_hint),
        settings = settings,
        onEvent = onEvent,
        enabled = settings.launcherEnabled,
    )
    SettingsSliderRow(
        slider = SettingsSlider.RESPONSE_SPEED,
        label = stringResource(R.string.black_hole_response_speed, settings.responseSpeed),
        supportingText = stringResource(R.string.black_hole_response_speed_hint),
        settings = settings,
        onEvent = onEvent,
    )
    SettingsSliderRow(
        slider = SettingsSlider.RESPONSE_SMOOTHNESS,
        label = stringResource(R.string.black_hole_response_smoothness, settings.responseSmoothness),
        supportingText = stringResource(R.string.black_hole_response_smoothness_hint),
        settings = settings,
        onEvent = onEvent,
    )
    SettingsSliderRow(
        slider = SettingsSlider.RECOIL_STRENGTH,
        label = stringResource(R.string.black_hole_recoil_strength, settings.recoilStrength),
        supportingText = stringResource(R.string.black_hole_recoil_strength_hint),
        settings = settings,
        onEvent = onEvent,
    )
    SettingsSliderRow(
        slider = SettingsSlider.RECOIL_RETURN,
        label = stringResource(R.string.black_hole_recoil_return, settings.recoilReturnSpeed),
        supportingText = stringResource(R.string.black_hole_recoil_return_hint),
        settings = settings,
        onEvent = onEvent,
        enabled = settings.recoilStrength > 0,
    )
}

@Composable
private fun QualitySetting.label(): String = stringResource(
    when (this) {
        QualitySetting.AUTO -> R.string.black_hole_quality_auto
        QualitySetting.LOW -> R.string.black_hole_quality_low
        QualitySetting.MEDIUM -> R.string.black_hole_quality_medium
        QualitySetting.HIGH -> R.string.black_hole_quality_high
    },
)

@Composable
private fun PictureLayer.label(): String = stringResource(
    when (this) {
        PictureLayer.DISK -> R.string.black_hole_layer_disk
        PictureLayer.STARS -> R.string.black_hole_layer_stars
        PictureLayer.HAZE -> R.string.black_hole_layer_haze
        PictureLayer.BLOOM -> R.string.black_hole_layer_bloom
    },
)

@Preview
@Composable
private fun BlackHoleSettingsScreenPreview() {
    BlackHoleSettingsScreen(state = BlackHoleSettingsState(), onEvent = {})
}

@Preview
@Composable
private fun BlackHoleSettingsScreenDebugPreview() {
    BlackHoleSettingsScreen(state = BlackHoleSettingsState(isDebugAvailable = true, isPanelExpanded = true), onEvent = {})
}

/** How much of the screen the settings may take, scrolled: the frame above keeps its half. */
private const val SETTINGS_HEIGHT_FRACTION = 0.45f
