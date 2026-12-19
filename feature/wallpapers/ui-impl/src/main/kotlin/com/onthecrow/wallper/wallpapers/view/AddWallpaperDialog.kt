package com.onthecrow.wallper.wallpapers.view

import androidx.annotation.DrawableRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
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
        AddOption(
            icon = R.drawable.ic_add_photo,
            title = stringResource(R.string.add_media),
            description = stringResource(R.string.add_media_description),
            onClick = onMediaClick,
        )
        AddOption(
            icon = R.drawable.ic_series,
            title = stringResource(R.string.add_series),
            description = stringResource(R.string.add_series_description),
            onClick = onSeriesClick,
        )
    }
}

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
        AddOption(
            icon = R.drawable.ic_series,
            title = stringResource(R.string.group_add_existing),
            description = stringResource(R.string.group_add_existing_description),
            onClick = onExistingClick,
            isAvailable = offersExisting,
        )
        AddOption(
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

/** A dialog of [options] and Cancel. */
@Composable
private fun OptionsDialog(onDismiss: () -> Unit, options: @Composable () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        confirmButton = {},
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(text = stringResource(android.R.string.cancel))
            }
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) { options() }
        },
    )
}

/** An option of a dialog; not [isAvailable], it is drawn as Material draws a disabled one and takes no press. */
@Composable
private fun AddOption(
    @DrawableRes icon: Int,
    title: String,
    description: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    isAvailable: Boolean = true,
) {
    val contentAlpha = if (isAvailable) 1f else DisabledContentAlpha
    Surface(
        onClick = onClick,
        enabled = isAvailable,
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surfaceContainerHighest,
        modifier = modifier.fillMaxWidth(),
    ) {
        Row(
            horizontalArrangement = Arrangement.spacedBy(16.dp),
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(16.dp),
        ) {
            // The whole of the place a badge would take, in the accent: no badge behind it.
            Icon(
                painter = painterResource(icon),
                contentDescription = null,
                tint = if (isAvailable) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface.copy(alpha = contentAlpha),
                modifier = Modifier.size(40.dp),
            )
            Column {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = contentAlpha),
                )
                Text(
                    text = description,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = contentAlpha),
                )
            }
        }
    }
}

/** Material's disabled content: 38 % of its colour. */
private const val DisabledContentAlpha = 0.38f

@Preview
@Composable
private fun AddWallpaperDialogPreview() {
    AddWallpaperDialog(onMediaClick = {}, onSeriesClick = {}, onDismiss = {})
}

@Preview
@Composable
private fun AddToSeriesDialogPreview() {
    AddToSeriesDialog(offersExisting = false, onExistingClick = {}, onGalleryClick = {}, onDismiss = {})
}
