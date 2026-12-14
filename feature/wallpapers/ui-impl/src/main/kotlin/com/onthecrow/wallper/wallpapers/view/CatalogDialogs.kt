package com.onthecrow.wallper.wallpapers.view

import android.text.format.Formatter
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.onthecrow.wallper.wallpapers.ui.R

/**
 * A catalog video is downloaded only once the user says so, knowing how large it is (mobile data). «Don't show
 * again» counts only with Download: cancelled, the next video asks again.
 */
@Composable
internal fun DownloadNoticeDialog(
    bytes: Long,
    onDownload: (dontShowAgain: Boolean) -> Unit,
    onDismiss: () -> Unit,
) {
    var dontShowAgain by rememberSaveable { mutableStateOf(false) }
    val size = Formatter.formatShortFileSize(LocalContext.current, bytes)
    AlertDialog(
        onDismissRequest = onDismiss,
        confirmButton = {
            TextButton(onClick = { onDownload(dontShowAgain) }) {
                Text(text = stringResource(R.string.catalog_download))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(text = stringResource(android.R.string.cancel))
            }
        },
        title = { Text(text = stringResource(R.string.catalog_notice_title)) },
        text = {
            Column {
                Text(text = stringResource(R.string.catalog_notice_text, size))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 16.dp)
                        .toggleable(value = dontShowAgain, role = Role.Checkbox, onValueChange = { dontShowAgain = it }),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Checkbox(checked = dontShowAgain, onCheckedChange = null)
                    Spacer(modifier = Modifier.width(12.dp))
                    Text(text = stringResource(R.string.catalog_notice_dont_show))
                }
            }
        },
    )
}

/** A tap on a card that is downloading: Stop ends the download, and what came goes. */
@Composable
internal fun StopDownloadDialog(onStop: () -> Unit, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        confirmButton = {
            TextButton(onClick = onStop) {
                Text(text = stringResource(R.string.catalog_stop))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(text = stringResource(R.string.catalog_continue))
            }
        },
        title = { Text(text = stringResource(R.string.catalog_stop_title)) },
        text = { Text(text = stringResource(R.string.catalog_stop_text)) },
    )
}

@Preview
@Composable
private fun DownloadNoticeDialogPreview() {
    DownloadNoticeDialog(bytes = 54_000_000, onDownload = {}, onDismiss = {})
}

@Preview
@Composable
private fun StopDownloadDialogPreview() {
    StopDownloadDialog(onStop = {}, onDismiss = {})
}
