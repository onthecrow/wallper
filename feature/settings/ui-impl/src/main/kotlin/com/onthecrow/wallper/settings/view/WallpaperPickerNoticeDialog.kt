package com.onthecrow.wallper.settings.view

import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import com.onthecrow.wallper.core.model.WallpaperPicker
import com.onthecrow.wallper.settings.ui.R

/**
 * What the system screen about to open asks of the user, before it first opens: it is the phone's, not
 * Wallper's, and nothing in it says that Wallper is still a step away. Continue opens it.
 */
@Composable
internal fun WallpaperPickerNoticeDialog(
    picker: WallpaperPicker,
    onContinue: () -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        confirmButton = {
            TextButton(onClick = onContinue) {
                Text(text = stringResource(R.string.settings_picker_notice_continue))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(text = stringResource(android.R.string.cancel))
            }
        },
        title = { Text(text = stringResource(R.string.settings_picker_notice_title)) },
        text = {
            Text(
                text = stringResource(
                    when (picker) {
                        WallpaperPicker.PREVIEW -> R.string.settings_picker_notice_preview
                        WallpaperPicker.LIVE_WALLPAPERS -> R.string.settings_picker_notice_live_wallpapers
                    }
                ),
            )
        },
    )
}

@Preview
@Composable
private fun PreviewNoticePreview() {
    WallpaperPickerNoticeDialog(picker = WallpaperPicker.PREVIEW, onContinue = {}, onDismiss = {})
}

@Preview
@Composable
private fun LiveWallpapersNoticePreview() {
    WallpaperPickerNoticeDialog(picker = WallpaperPicker.LIVE_WALLPAPERS, onContinue = {}, onDismiss = {})
}
