package com.onthecrow.wallper.wallpapers.group

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.onthecrow.wallper.core.designsystem.component.colorpicker.ColorPicker
import com.onthecrow.wallper.core.designsystem.component.colorpicker.ColorPickerDefaults
import com.onthecrow.wallper.core.designsystem.component.colorpicker.HsvColor
import com.onthecrow.wallper.core.designsystem.component.phoneframe.PhoneFramedScreen
import com.onthecrow.wallper.core.designsystem.component.phoneframe.rememberScreenAspectRatio
import com.onthecrow.wallper.core.designsystem.component.wallpaperTint
import com.onthecrow.wallper.wallpapers.model.WallpaperItem
import com.onthecrow.wallper.wallpapers.ui.R
import com.onthecrow.wallper.wallpapers.view.WallpaperPicture

/**
 * The series' tint: a member's picture in a phone frame, seen through the tint as the wallpaper will be, over
 * a panel with the tint's colour and its switch, as the editor has them for one wallpaper. The picture is the
 * first member the tint shows on (a built-in isn't tinted); it is the member's picture as the lists show it,
 * not its crop: what the tint does to it is what there is to see.
 */
@Composable
internal fun TintStep(state: GroupEditorState, onEvent: (GroupEditorEvent) -> Unit) {
    val shown = state.memberItems.firstOrNull { it.builtIn == null } ?: state.memberItems.firstOrNull()
    Column(modifier = Modifier.fillMaxSize()) {
        PhoneFramedScreen(
            aspectRatio = rememberScreenAspectRatio(),
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
        ) {
            TintedPicture(wallpaper = shown, tint = state.tint)
        }
        TintPanel(
            tint = state.tint,
            onColorChange = { onEvent(GroupEditorEvent.OnTintColorChange(it)) },
            onToggle = { onEvent(GroupEditorEvent.OnTintToggle) },
            modifier = Modifier.padding(start = PanelMargin, end = PanelMargin, bottom = PanelMargin),
        )
    }
    if (state.tintNotice != null) {
        SeriesTintNoticeDialog(
            onConfirm = { dontShowAgain -> onEvent(GroupEditorEvent.OnTintNoticeConfirm(dontShowAgain)) },
            onDismiss = { onEvent(GroupEditorEvent.OnTintNoticeDismiss) },
        )
    }
}

/** [wallpaper]'s picture over the whole screen of the frame, through [tint] unless it is a built-in's. */
@Composable
private fun TintedPicture(wallpaper: WallpaperItem?, tint: GroupTint) {
    Box(Modifier.fillMaxSize().background(Color.Black)) {
        if (wallpaper != null) {
            WallpaperPicture(wallpaper, Modifier.fillMaxSize())
            if (wallpaper.builtIn == null) {
                Box(Modifier.fillMaxSize().wallpaperTint(tint.tint?.multiplierArgb))
            }
        }
    }
}

/** The tint's colour and its switch, whose row says «Tint enabled» or «Tint disabled». */
@Composable
private fun TintPanel(
    tint: GroupTint,
    onColorChange: (HsvColor) -> Unit,
    onToggle: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(PanelCornerRadius),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        shadowElevation = PanelElevation,
    ) {
        Column(modifier = Modifier.padding(top = 12.dp, bottom = 4.dp)) {
            ColorPicker(
                color = tint.color,
                onColorChange = onColorChange,
                modifier = Modifier.padding(horizontal = TintPanelPadding - ColorPickerDefaults.EdgeInset),
            )
            // The row toggles as a whole, like the settings' switches, and says which way it is.
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .toggleable(value = tint.isOn, role = Role.Switch, onValueChange = { onToggle() })
                    .padding(horizontal = TintPanelPadding, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                AnimatedContent(
                    targetState = tint.isOn,
                    modifier = Modifier.weight(1f),
                    transitionSpec = { fadeIn() togetherWith fadeOut() },
                    contentAlignment = Alignment.CenterStart,
                    label = "tint switch label",
                ) { isOn ->
                    Text(
                        text = stringResource(if (isOn) R.string.group_tint_enabled else R.string.group_tint_disabled),
                        style = MaterialTheme.typography.bodyLarge,
                    )
                }
                Switch(checked = tint.isOn, onCheckedChange = null)
            }
        }
    }
}

/**
 * What a series' tint does, before it is switched on: it takes the place of each wallpaper's own while that
 * shows in the series. «Don't show again» is kept only with OK.
 */
@Composable
private fun SeriesTintNoticeDialog(onConfirm: (dontShowAgain: Boolean) -> Unit, onDismiss: () -> Unit) {
    var dontShowAgain by rememberSaveable { mutableStateOf(false) }
    AlertDialog(
        onDismissRequest = onDismiss,
        confirmButton = { TextButton(onClick = { onConfirm(dontShowAgain) }) { Text(stringResource(android.R.string.ok)) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(android.R.string.cancel)) } },
        title = { Text(stringResource(R.string.group_tint_notice_title)) },
        text = {
            Column {
                Text(stringResource(R.string.group_tint_notice_text))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 16.dp)
                        .toggleable(value = dontShowAgain, role = Role.Checkbox, onValueChange = { dontShowAgain = it }),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Checkbox(checked = dontShowAgain, onCheckedChange = null)
                    Spacer(modifier = Modifier.width(12.dp))
                    Text(stringResource(R.string.group_tint_notice_dont_show))
                }
            }
        },
    )
}

private val TintPanelPadding = 20.dp

@Preview
@Composable
private fun TintStepPreview() {
    TintStep(state = GroupEditorState(step = GroupEditorStep.TINT, tint = GroupTint(isOn = true)), onEvent = {})
}
