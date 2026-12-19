package com.onthecrow.wallper.series

import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import com.onthecrow.wallper.core.designsystem.component.DialogOption
import com.onthecrow.wallper.core.designsystem.component.OptionsDialog
import com.onthecrow.wallper.series.ui.R

/**
 * Where a series' «Add wallpaper» takes them from, asked every time: the wallpapers there are (dimmed while
 * there are none to pick: [offersExisting]), or the gallery, whose photos and videos become wallpapers first.
 */
@Composable
internal fun AddToSeriesDialog(
    offersExisting: Boolean,
    onExistingClick: () -> Unit,
    onGalleryClick: () -> Unit,
    onDismiss: () -> Unit,
) {
    OptionsDialog(onDismiss = onDismiss) {
        DialogOption(
            icon = R.drawable.ic_series,
            title = stringResource(R.string.group_add_existing),
            description = stringResource(R.string.group_add_existing_description),
            onClick = onExistingClick,
            isAvailable = offersExisting,
        )
        DialogOption(
            icon = R.drawable.ic_add_photo,
            title = stringResource(R.string.group_add_gallery),
            description = stringResource(R.string.group_add_gallery_description),
            onClick = onGalleryClick,
        )
    }
}

/**
 * Leaving a series that isn't saved, with wallpapers made for it from the gallery: they go with it, unless the
 * user keeps them as wallpapers of their own. Back or a tap outside stays in the series.
 */
@Composable
internal fun KeepAddedDialog(count: Int, onDelete: () -> Unit, onKeep: () -> Unit, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        confirmButton = { TextButton(onClick = onDelete) { Text(text = stringResource(R.string.group_leave_delete)) } },
        dismissButton = { TextButton(onClick = onKeep) { Text(text = stringResource(R.string.group_leave_keep)) } },
        title = { Text(text = stringResource(R.string.group_leave_title)) },
        text = { Text(text = pluralStringResource(R.plurals.group_leave_text, count, count)) },
    )
}

@Preview
@Composable
private fun AddToSeriesDialogPreview() {
    AddToSeriesDialog(offersExisting = false, onExistingClick = {}, onGalleryClick = {}, onDismiss = {})
}
