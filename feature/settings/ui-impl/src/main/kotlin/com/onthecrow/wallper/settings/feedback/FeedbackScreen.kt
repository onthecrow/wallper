@file:OptIn(ExperimentalMaterial3Api::class)

package com.onthecrow.wallper.settings.feedback

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.CenterAlignedTopAppBar
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.onthecrow.wallper.settings.domain.Feedback
import com.onthecrow.wallper.settings.domain.FeedbackResult
import com.onthecrow.wallper.settings.ui.R
import com.onthecrow.wallper.settings.view.SwitchItem
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.launch

/**
 * A message to the author: what the user writes, maybe how to answer them, maybe the app's log with it. Under
 * the fields it says what else goes: the app's version and the phone's model. Once sent, the form gives way to
 * a thank-you; a message that didn't go stays to be sent again, and a snackbar says why.
 */
@Composable
internal fun FeedbackScreen(
    state: FeedbackState,
    eventFlow: Flow<FeedbackEvent>,
    onEvent: (FeedbackEvent) -> Unit,
    modifier: Modifier = Modifier,
) {
    val snackbars = remember { SnackbarHostState() }
    val messages = FeedbackResult.entries.associateWith { stringResource(it.messageRes()) }
    LaunchedEffect(eventFlow) {
        eventFlow.collect { event ->
            if (event is FeedbackEvent.OnSendFailed) {
                // Its own coroutine: a snackbar waits until it is gone.
                launch { snackbars.showSnackbar(messages.getValue(event.result), duration = SnackbarDuration.Long) }
            }
        }
    }

    Scaffold(
        modifier = modifier,
        snackbarHost = { SnackbarHost(snackbars) },
        topBar = {
            CenterAlignedTopAppBar(
                title = { Text(text = stringResource(R.string.feedback_title)) },
                navigationIcon = {
                    IconButton(onClick = { onEvent(FeedbackEvent.OnBackClick) }) {
                        Icon(
                            painter = painterResource(R.drawable.ic_arrow_back),
                            contentDescription = stringResource(R.string.settings_back),
                        )
                    }
                },
            )
        },
    ) { padding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .imePadding(),
        ) {
            if (state.isSent) Sent(onEvent) else Form(state, onEvent)
        }
    }
}

@Composable
private fun Form(state: FeedbackState, onEvent: (FeedbackEvent) -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        OutlinedTextField(
            value = state.message,
            onValueChange = { onEvent(FeedbackEvent.OnMessageChange(it)) },
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 160.dp)
                .padding(horizontal = 16.dp),
            enabled = !state.isSending,
            label = { Text(text = stringResource(R.string.feedback_message)) },
            supportingText = {
                Text(
                    text = stringResource(R.string.feedback_message_count, state.message.length, Feedback.MAX_MESSAGE),
                    modifier = Modifier.fillMaxWidth(),
                    textAlign = TextAlign.End,
                )
            },
            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
        )
        OutlinedTextField(
            value = state.contact,
            onValueChange = { onEvent(FeedbackEvent.OnContactChange(it)) },
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp),
            enabled = !state.isSending,
            label = { Text(text = stringResource(R.string.feedback_contact)) },
            supportingText = { Text(text = stringResource(R.string.feedback_contact_summary)) },
            singleLine = true,
        )
        SwitchItem(
            title = stringResource(R.string.feedback_attach_log),
            summary = stringResource(R.string.feedback_attach_log_summary),
            checked = state.attachLog,
            onCheckedChange = { if (!state.isSending) onEvent(FeedbackEvent.OnAttachLogChange(it)) },
        )
        Text(
            text = stringResource(R.string.feedback_what_goes),
            modifier = Modifier.padding(horizontal = 16.dp),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            style = MaterialTheme.typography.bodySmall,
        )
        Button(
            onClick = { onEvent(FeedbackEvent.OnSendClick(state.feedback)) },
            modifier = Modifier
                .align(Alignment.End)
                .padding(horizontal = 16.dp),
            enabled = state.canSend,
        ) {
            if (state.isSending) {
                CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
            } else {
                Text(text = stringResource(R.string.feedback_send))
            }
        }
    }
}

@Composable
private fun Sent(onEvent: (FeedbackEvent) -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(32.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterVertically),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Icon(
            painter = painterResource(R.drawable.ic_check),
            contentDescription = null,
            modifier = Modifier.size(48.dp),
            tint = MaterialTheme.colorScheme.primary,
        )
        Text(
            text = stringResource(R.string.feedback_sent_title),
            style = MaterialTheme.typography.headlineSmall,
            textAlign = TextAlign.Center,
        )
        Text(
            text = stringResource(R.string.feedback_sent_text),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            style = MaterialTheme.typography.bodyLarge,
            textAlign = TextAlign.Center,
        )
        Button(onClick = { onEvent(FeedbackEvent.OnBackClick) }) {
            Text(text = stringResource(R.string.feedback_done))
        }
    }
}

/** Why a message wasn't sent, for the user. */
private fun FeedbackResult.messageRes(): Int = when (this) {
    FeedbackResult.TOO_MANY -> R.string.feedback_error_too_many
    FeedbackResult.NO_CONNECTION -> R.string.feedback_error_no_connection
    FeedbackResult.SENT, FeedbackResult.FAILED -> R.string.feedback_error_failed
}

@Preview
@Composable
private fun FeedbackScreenPreview() {
    FeedbackScreen(state = FeedbackState(message = "The glow is lovely"), eventFlow = emptyFlow(), onEvent = {})
}

@Preview
@Composable
private fun FeedbackSentPreview() {
    FeedbackScreen(state = FeedbackState(isSent = true), eventFlow = emptyFlow(), onEvent = {})
}
