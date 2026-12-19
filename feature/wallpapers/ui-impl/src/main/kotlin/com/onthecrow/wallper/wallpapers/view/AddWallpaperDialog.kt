package com.onthecrow.wallper.wallpapers.view

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import com.onthecrow.wallper.core.designsystem.component.DialogOption
import com.onthecrow.wallper.core.designsystem.component.OptionsDialog
import com.onthecrow.wallper.wallpapers.ui.R

/**
 * What the «+» adds: a new wallpaper from the gallery, one or several at once, or a series. No title: the «+»
 * says what it is for, and each option says where it starts from.
 */
@Composable
internal fun AddWallpaperDialog(
    onMediaClick: () -> Unit,
    onSeriesClick: () -> Unit,
    onDismiss: () -> Unit,
) {
    OptionsDialog(onDismiss = onDismiss) {
        DialogOption(
            icon = R.drawable.ic_add_photo,
            title = stringResource(R.string.add_media),
            description = stringResource(R.string.add_media_description),
            onClick = onMediaClick,
        )
        DialogOption(
            icon = R.drawable.ic_series,
            title = stringResource(R.string.add_series),
            description = stringResource(R.string.add_series_description),
            onClick = onSeriesClick,
        )
    }
}

@Preview
@Composable
private fun AddWallpaperDialogPreview() {
    AddWallpaperDialog(onMediaClick = {}, onSeriesClick = {}, onDismiss = {})
}
