package com.onthecrow.wallper.core.designsystem.component

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import com.onthecrow.wallper.core.designsystem.component.suggest.SuggestState
import com.onthecrow.wallper.core.designsystem.component.suggest.suggest
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.onthecrow.wallper.core.designsystem.R

/**
 * The row every screen that edits a wallpaper ends with: [SaveButton] at its end, 16 dp from the screen's edge and
 * from what is under the row, with whatever else the screen has for it ([content]) before the button. The same
 * row on each of them, so that Save is where it was when the editor of several goes from one to another.
 */
@Composable
fun SaveBar(
    onSaveClick: () -> Unit,
    canSave: Boolean,
    modifier: Modifier = Modifier,
    content: @Composable RowScope.() -> Unit = {},
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(start = 16.dp, end = 16.dp, bottom = 16.dp, top = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        content()
        SaveButton(onClick = onSaveClick, enabled = canSave)
    }
}

/** Save, as every screen that edits a wallpaper has it. */
@Composable
fun SaveButton(onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true) {
    Button(onClick = onClick, enabled = enabled, modifier = modifier) {
        Icon(painter = painterResource(R.drawable.ic_save_outline), contentDescription = null)
        Spacer(modifier = Modifier.size(8.dp))
        Text(text = stringResource(R.string.save))
    }
}

/**
 * Opens the list of the wallpapers the editor has open: the last of the bar's actions on every screen it shows,
 * in the accent.
 */
@Composable
fun EditorListButton(onClick: () -> Unit, modifier: Modifier = Modifier) {
    // On whichever page shows first, once.
    val suggest = SuggestState(
        key = "editor_list",
        title = stringResource(R.string.editor_list),
        text = stringResource(R.string.suggest_editor_list_text),
        lifts = false,
        shape = CircleShape,
    )
    IconButton(onClick = onClick, modifier = modifier.suggest(suggest)) {
        Icon(
            painter = painterResource(R.drawable.ic_list),
            contentDescription = stringResource(R.string.editor_list),
            tint = MaterialTheme.colorScheme.primary,
        )
    }
}

/** Undoes every change made on the screen, or what else [description] says. Appears once there is one. */
@Composable
fun ResetButton(
    visible: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    description: String = stringResource(R.string.reset),
) {
    AnimatedVisibility(
        visible = visible,
        modifier = modifier,
        enter = fadeIn() + scaleIn(initialScale = 0.5f),
        exit = fadeOut() + scaleOut(targetScale = 0.5f),
    ) {
        IconButton(onClick = onClick) {
            Icon(painter = painterResource(R.drawable.ic_reset), contentDescription = description)
        }
    }
}

/** Leaving throws away what was changed and not saved; [text] says what. Back or a tap outside stays. */
@Composable
fun LeaveWithoutSavingDialog(text: String, onConfirm: () -> Unit, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        confirmButton = { TextButton(onClick = onConfirm) { Text(stringResource(R.string.leave)) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(android.R.string.cancel)) } },
        title = { Text(stringResource(R.string.leave_without_saving_title)) },
        text = { Text(text) },
    )
}

@Preview
@Composable
private fun SaveBarPreview() {
    SaveBar(onSaveClick = {}, canSave = true)
}
