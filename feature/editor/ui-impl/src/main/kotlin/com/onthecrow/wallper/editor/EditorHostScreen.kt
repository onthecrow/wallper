package com.onthecrow.wallper.editor

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import com.onthecrow.wallper.core.designsystem.component.LeaveWithoutSavingDialog
import com.onthecrow.wallper.editor.ui.R
import com.onthecrow.wallper.editor.view.EntryList
import com.onthecrow.wallper.editor.view.EntryListHost

/**
 * The editor: the wallpapers of [destination], each on the page its feature gives for it ([providers]), one page
 * on screen at a time, with the list of them all beside it. Leaving and saving concern them all: every page
 * sends its back and its Save here ([EditorHost]).
 */
@Composable
internal fun EditorHostScreen(
    destination: EditorDestination,
    providers: List<EditorPageProvider>,
    state: EditorHostState,
    onEvent: (EditorHostEvent) -> Unit,
    modifier: Modifier = Modifier,
) {
    val host = remember(destination) { Host(order = (destination as? EditorDestination.Edit)?.wallpaperIds.orEmpty(), onEvent = onEvent) }
    // Every page lives for as long as the editor does, whichever shows: so does what each keeps.
    val pages = providers.flatMap { provider -> key(provider) { provider.rememberPages(destination, host) } }
    // None picked yet: the editor opens on the first wallpaper of its list.
    var shownPage by rememberSaveable { mutableIntStateOf(NO_PAGE) }
    // A page whose wallpapers are all gone gives way too.
    val current = pages.getOrNull(shownPage)?.takeIf { it.entries.isNotEmpty() }
        ?: entriesInOrder(pages, host.order).firstOrNull()?.first
    SideEffect {
        host.pages = pages
        host.current = current
        host.state = state
    }

    val isEmpty = pages.none { it.entries.isNotEmpty() }
    LaunchedEffect(isEmpty) {
        if (isEmpty) onEvent(EditorHostEvent.OnEmptied)
    }

    // A save goes through the pages in turn, each on screen meanwhile: what it asks or shows is on its page.
    LaunchedEffect(state.saveRun) {
        if (!state.isSaving) return@LaunchedEffect
        val only = state.saveOnly
        // Only what has something to save: an untouched page would save its wallpapers as they are.
        val toSave = host.pages.filter { page -> page.entries.any { it.isUnsaved && (only == null || it.key == only) } }
        for (page in toSave) {
            shownPage = host.pages.indexOf(page)
            // Its screen first, then its save.
            withFrameNanos { }
            if (!page.save(only)) {
                onEvent(EditorHostEvent.OnSaveEnded(saved = false))
                return@LaunchedEffect
            }
        }
        onEvent(EditorHostEvent.OnSaveEnded(saved = true))
    }

    // The last handler here is the first one asked: the list closes first, then what the page has open, and
    // only then back leaves; with several wallpapers and anything changed, after it asked.
    BackHandler(enabled = host.asksBeforeLeaving) { host.onCloseClick() }
    EntryListHost(
        isOpen = state.isListOpen,
        onClose = { onEvent(EditorHostEvent.OnListClose) },
        modifier = modifier,
        list = {
            EntryList(
                entries = host.entries.map { it.second },
                currentKey = current?.currentKey,
                isOpen = state.isListOpen,
                canRemove = host.isBatch && !state.isSaving,
                onEntryClick = { key ->
                    host.entries.firstOrNull { it.second.key == key }?.first?.let { page ->
                        shownPage = pages.indexOf(page)
                        page.show(key)
                    }
                    onEvent(EditorHostEvent.OnListClose)
                },
                onRemoveClick = { key -> host.entries.firstOrNull { it.second.key == key }?.first?.remove(key) },
                onAddClick = pages.firstNotNullOfOrNull { it.onAddClick },
                onOutsideTap = { onEvent(EditorHostEvent.OnListClose) },
            )
        },
    ) {
        if (current != null) {
            key(current) { current.Content(Modifier.fillMaxSize()) }
        }
    }
    BackHandler(enabled = state.isListOpen) { onEvent(EditorHostEvent.OnListClose) }

    when (val question = state.question) {
        HostQuestion.Discard -> LeaveWithoutSavingDialog(
            text = stringResource(R.string.editor_discard_text),
            onConfirm = { onEvent(EditorHostEvent.OnDiscardConfirm) },
            onDismiss = { onEvent(EditorHostEvent.OnQuestionDismiss) },
        )
        is HostQuestion.SaveAll -> AlertDialog(
            onDismissRequest = { onEvent(EditorHostEvent.OnQuestionDismiss) },
            // One under another: three don't fit in a row. Only «Save all» is filled: what Save means with several open.
            confirmButton = {
                Column(modifier = Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                    Button(onClick = { onEvent(EditorHostEvent.OnSaveConfirm) }, modifier = Modifier.fillMaxWidth()) {
                        Text(stringResource(R.string.editor_save_all))
                    }
                    if (question.current != null) {
                        TextButton(onClick = { onEvent(EditorHostEvent.OnSaveCurrentConfirm) }, modifier = Modifier.fillMaxWidth()) {
                            Text(stringResource(R.string.editor_save_current))
                        }
                    }
                    TextButton(onClick = { onEvent(EditorHostEvent.OnQuestionDismiss) }, modifier = Modifier.fillMaxWidth()) {
                        Text(stringResource(android.R.string.cancel))
                    }
                }
            },
            title = { Text(stringResource(R.string.editor_save_all_title)) },
            text = { Text(pluralStringResource(R.plurals.editor_save_all_text, question.count, question.count)) },
        )
        null -> Unit
    }
}

/**
 * The editor as its pages see it. What it says follows the pages and the state, a frame behind them: they are
 * handed over after each composition.
 */
@Stable
private class Host(
    /** The saved wallpapers in the order the editor was given them. */
    val order: List<Int>,
    private val onEvent: (EditorHostEvent) -> Unit,
) : EditorHost {
    var pages: List<EditorPage> by mutableStateOf(emptyList())
    var current: EditorPage? by mutableStateOf(null)
    var state: EditorHostState by mutableStateOf(EditorHostState())

    val entries: List<Pair<EditorPage, EditorEntry>> by derivedStateOf { entriesInOrder(pages, order) }

    override val isBatch: Boolean get() = entries.size > 1
    override val hasList: Boolean get() = isBatch || pages.any { it.onAddClick != null }
    override val canSave: Boolean get() = !state.isSaving && pages.all { it.entries.isEmpty() || it.canSave }
    override val position: Int get() = entries.indexOfFirst { it.second.key == current?.currentKey } + 1
    override val total: Int get() = entries.size
    override val isListOpen: Boolean get() = state.isListOpen

    override fun onListClick() = onEvent(EditorHostEvent.OnListClick)
    /** Leaving several wallpapers loses what was changed in them; with one, its page asks what it would alone. */
    val asksBeforeLeaving: Boolean get() = isBatch && entries.any { it.second.isUnsaved }

    override fun onSaveClick() = onEvent(
        EditorHostEvent.OnSaveClick(
            count = entries.count { it.second.isUnsaved },
            current = entries.firstOrNull { it.second.key == current?.currentKey && it.second.isUnsaved }?.second?.key,
        ),
    )
    override fun onCloseClick() = onEvent(EditorHostEvent.OnCloseClick(asks = asksBeforeLeaving))
}

/** Every wallpaper with its page: the saved ones in the [order] the editor was given, then those being made. */
private fun entriesInOrder(pages: List<EditorPage>, order: List<Int>): List<Pair<EditorPage, EditorEntry>> =
    pages.flatMap { page -> page.entries.map { page to it } }
        .sortedBy { (_, entry) -> order.indexOf(entry.wallpaperId).takeIf { it >= 0 } ?: Int.MAX_VALUE }

/** Changed, or not a wallpaper yet: leaving would lose it, and a save has something to do. */
private val EditorEntry.isUnsaved: Boolean get() = isEdited || wallpaperId == null

private const val NO_PAGE = -1
