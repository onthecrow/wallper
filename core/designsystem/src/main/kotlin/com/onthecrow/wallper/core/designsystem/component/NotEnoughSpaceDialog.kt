package com.onthecrow.wallper.core.designsystem.component

import android.content.ActivityNotFoundException
import android.content.Intent
import android.os.Build
import android.os.storage.StorageManager
import android.text.format.Formatter
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import com.onthecrow.wallper.core.designsystem.R

/**
 * The picked media doesn't fit on the phone: Wallper keeps a copy of each. It says how much they need and how
 * much there is, and offers the system's screen that frees space (Android 7.1 and later), which closes it too.
 * The main list and the editor, where more can be picked, ask alike.
 */
@Composable
fun NotEnoughSpaceDialog(neededBytes: Long, availableBytes: Long, onDismiss: () -> Unit) {
    val context = LocalContext.current
    AlertDialog(
        onDismissRequest = onDismiss,
        confirmButton = {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N_MR1) {
                TextButton(
                    onClick = {
                        try {
                            context.startActivity(Intent(StorageManager.ACTION_MANAGE_STORAGE))
                        } catch (_: ActivityNotFoundException) {
                            // A phone without that screen: the dialog has said what to do.
                        }
                        onDismiss()
                    },
                ) {
                    Text(text = stringResource(R.string.no_space_free_up))
                }
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(text = stringResource(android.R.string.cancel))
            }
        },
        title = { Text(text = stringResource(R.string.no_space_title)) },
        text = {
            Text(
                text = stringResource(
                    R.string.no_space_text,
                    Formatter.formatShortFileSize(context, neededBytes),
                    Formatter.formatShortFileSize(context, availableBytes.coerceAtLeast(0)),
                ),
            )
        },
    )
}

@Preview
@Composable
private fun NotEnoughSpaceDialogPreview() {
    NotEnoughSpaceDialog(neededBytes = 3_200_000_000, availableBytes = 900_000_000, onDismiss = {})
}
