package com.onthecrow.wallper.editor.view

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.onthecrow.wallper.editor.SharedChange
import com.onthecrow.wallper.editor.ui.R

/**
 * A setting changed for the media on screen: for every media, or only this one? With [overwrites] it says that
 * some of the others have their own, which «for all» replaces. Back or a tap outside leaves all as it was.
 */
@Composable
internal fun ApplyToAllDialog(
    change: SharedChange,
    overwrites: Boolean,
    onAll: () -> Unit,
    onThis: () -> Unit,
    onDismiss: () -> Unit,
) {
    val (title, text) = when (change) {
        is SharedChange.TintSwitch -> R.string.editor_apply_tint_title to
            if (change.isOn) R.string.editor_apply_tint_on else R.string.editor_apply_tint_off
        is SharedChange.Optimised -> R.string.editor_apply_optimised_title to
            if (change.isOptimised) R.string.editor_apply_optimised_on else R.string.editor_apply_optimised_off
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        confirmButton = { TextButton(onClick = onAll) { Text(stringResource(R.string.editor_apply_all)) } },
        dismissButton = { TextButton(onClick = onThis) { Text(stringResource(R.string.editor_apply_this)) } },
        title = { Text(stringResource(title)) },
        text = {
            Column {
                Text(stringResource(text))
                if (overwrites) {
                    Spacer(Modifier.height(12.dp))
                    Text(stringResource(R.string.editor_apply_overwrites), color = MaterialTheme.colorScheme.error)
                }
            }
        },
    )
}

/** Undo the changes of the media on screen, or of all of them? */
@Composable
internal fun ResetDialog(onAll: () -> Unit, onThis: () -> Unit, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        confirmButton = { TextButton(onClick = onAll) { Text(stringResource(R.string.editor_reset_all)) } },
        dismissButton = { TextButton(onClick = onThis) { Text(stringResource(R.string.editor_reset_this)) } },
        title = { Text(stringResource(R.string.editor_reset_title)) },
        text = { Text(stringResource(R.string.editor_reset_text)) },
    )
}

/** Leaving an editor of several media throws all of them away. */
@Composable
internal fun DiscardDialog(onConfirm: () -> Unit, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        confirmButton = { TextButton(onClick = onConfirm) { Text(stringResource(R.string.editor_discard_confirm)) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(android.R.string.cancel)) } },
        title = { Text(stringResource(R.string.editor_discard_title)) },
        text = { Text(stringResource(R.string.editor_discard_text)) },
    )
}

/** Save saves every media, not only the one on screen: it says how many. */
@Composable
internal fun SaveAllDialog(count: Int, onConfirm: () -> Unit, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        confirmButton = { TextButton(onClick = onConfirm) { Text(stringResource(R.string.editor_save)) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(android.R.string.cancel)) } },
        title = { Text(stringResource(R.string.editor_save_all_title)) },
        text = { Text(pluralStringResource(R.plurals.editor_save_all_text, count, count)) },
    )
}

/**
 * A media couldn't be exported or saved, and says why: try again, stop (Cancel, back or a tap outside), or,
 * where there are others to save ([onSkip]), go on without it.
 */
@Composable
internal fun SaveFailedDialog(error: Throwable, onSkip: (() -> Unit)?, onRetry: () -> Unit, onCancel: () -> Unit) {
    AlertDialog(
        onDismissRequest = onCancel,
        confirmButton = {
            if (onSkip != null) TextButton(onClick = onSkip) { Text(stringResource(R.string.editor_save_skip)) }
            TextButton(onClick = onRetry) { Text(stringResource(R.string.editor_save_retry)) }
        },
        dismissButton = { TextButton(onClick = onCancel) { Text(stringResource(android.R.string.cancel)) } },
        title = { Text(stringResource(R.string.editor_save_failed_title)) },
        text = {
            Column {
                Text(stringResource(if (onSkip != null) R.string.editor_save_failed_text else R.string.editor_save_failed_single_text))
                error.message?.takeIf { it.isNotBlank() }?.let { message ->
                    Spacer(Modifier.height(12.dp))
                    Text(message, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 4)
                }
            }
        },
    )
}

@Preview
@Composable
private fun ApplyToAllDialogPreview() {
    ApplyToAllDialog(SharedChange.TintSwitch(isOn = true), overwrites = true, onAll = {}, onThis = {}, onDismiss = {})
}

@Preview
@Composable
private fun SaveFailedDialogPreview() {
    SaveFailedDialog(IllegalStateException("No space left on device"), onSkip = {}, onRetry = {}, onCancel = {})
}
