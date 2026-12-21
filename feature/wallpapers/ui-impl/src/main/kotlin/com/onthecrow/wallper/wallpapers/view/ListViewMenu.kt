package com.onthecrow.wallper.wallpapers.view

import androidx.annotation.StringRes
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.DropdownMenuGroup
import androidx.compose.material3.DropdownMenuPopup
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MenuDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import com.onthecrow.wallper.core.designsystem.component.suggest.SuggestState
import com.onthecrow.wallper.core.designsystem.component.suggest.suggest
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.onthecrow.wallper.settings.domain.CollectionFilter
import com.onthecrow.wallper.settings.domain.MainListGrouping
import com.onthecrow.wallper.settings.domain.MainListSort
import com.onthecrow.wallper.wallpapers.model.ListView
import com.onthecrow.wallper.wallpapers.ui.R

/**
 * How the main list shows its wallpapers, a button in the app bar: Material's menu with the sections on or off,
 * the order, and which of the collection's show. A filter that leaves something out puts a dot in the tertiary on the
 * button, as the list no longer has everything: the button itself is in the accent. The menu stays open while the list changes behind it, to change
 * more than one; a tap outside closes it.
 *
 * Material's expressive menu: each part a raised group of its own, with Material's gap between them; the order
 * and the filter under a title as the settings' sections have theirs (in the accent, smaller than the options, a
 * heading for screen readers). Every option keeps room for its tick, so a pick moves no text and the menu keeps
 * its width; the highlight and the tick fade in and out. A picked option is in the accent, as the titles are: its
 * text and tick, on a highlight of it ([PickedHighlightAlpha]). Material's own colours for it are the tertiary's
 * container, a hue the menu has nowhere else.
 */
@Composable
internal fun ListViewMenu(
    view: ListView,
    onGroupingPick: (MainListGrouping) -> Unit,
    onSortPick: (MainListSort) -> Unit,
    onFilterPick: (CollectionFilter) -> Unit,
    modifier: Modifier = Modifier,
) {
    var expanded by remember { mutableStateOf(false) }
    // What the button is for, said once: after the cards' own suggest.
    val suggest = SuggestState(
        key = "list_view",
        title = stringResource(R.string.suggest_view_title),
        text = stringResource(R.string.suggest_view_text),
        priority = 1,
        lifts = false,
        shape = CircleShape,
    )
    Box(modifier = modifier) {
        IconButton(onClick = { expanded = true }, modifier = Modifier.suggest(suggest)) {
            BadgedBox(
                badge = {
                    if (view.collectionFilter != CollectionFilter.ALL) {
                        Badge(containerColor = MaterialTheme.colorScheme.tertiary)
                    }
                },
            ) {
                Icon(
                    painter = painterResource(R.drawable.ic_filter_list),
                    contentDescription = stringResource(R.string.list_view_menu),
                )
            }
        }
        DropdownMenuPopup(expanded = expanded, onDismissRequest = { expanded = false }) {
            MenuGroup(index = 0) {
                ChoiceSection(
                    title = R.string.list_group,
                    choices = MainListGrouping.entries,
                    selected = view.grouping,
                    text = { it.labelRes },
                    onPick = onGroupingPick,
                )
            }
            Spacer(modifier = Modifier.height(MenuDefaults.GroupSpacing))
            MenuGroup(index = 1) {
                ChoiceSection(
                    title = R.string.list_order,
                    choices = MainListSort.entries,
                    selected = view.sort,
                    text = { it.labelRes },
                    onPick = onSortPick,
                )
            }
            Spacer(modifier = Modifier.height(MenuDefaults.GroupSpacing))
            MenuGroup(index = 2) {
                ChoiceSection(
                    title = R.string.list_show,
                    choices = CollectionFilter.entries,
                    selected = view.collectionFilter,
                    text = { it.labelRes },
                    onPick = onFilterPick,
                )
            }
        }
    }
}

/** One of the menu's [GROUPS], shaped for its [index] among them. */
@Composable
private fun MenuGroup(index: Int, content: @Composable ColumnScope.() -> Unit) {
    DropdownMenuGroup(
        shapes = MenuDefaults.groupShape(index = index, count = GROUPS),
        // A step above Material's own, which is all but the background in the dark and lost the menu over the list.
        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
        shadowElevation = MenuElevation,
        content = content,
    )
}

/** One choice of several under its [title]: [selected] ticked, as radio buttons are to screen readers. */
@Composable
private fun <T> ChoiceSection(
    @StringRes title: Int,
    choices: List<T>,
    selected: T,
    text: (T) -> Int,
    onPick: (T) -> Unit,
) {
    Text(
        text = stringResource(title),
        style = MaterialTheme.typography.labelLarge,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier
            .padding(start = TextStart, end = OptionPadding, top = 8.dp, bottom = 4.dp)
            .semantics { heading() },
    )
    Column(modifier = Modifier.selectableGroup()) {
        choices.forEachIndexed { index, choice ->
            val isSelected = choice == selected
            MenuOption(
                text = stringResource(text(choice)),
                selected = isSelected,
                shape = MenuDefaults.itemShape(index = index, count = choices.size).selectedShape,
                modifier = Modifier.selectable(
                    selected = isSelected,
                    role = Role.RadioButton,
                    onClick = { if (!isSelected) onPick(choice) },
                ),
            )
        }
    }
}

/**
 * An option of the menu: its tick's room, then its [text]; picked, both in the accent on a highlight of it, which
 * fade in and out together. [modifier] makes it one of a choice: it goes
 * inside the option's [shape], so that the ripple stays in it.
 */
@Composable
private fun MenuOption(text: String, selected: Boolean, shape: Shape, modifier: Modifier) {
    val colors = MenuDefaults.selectableItemColors()
    val picked by animateFloatAsState(
        targetValue = if (selected) 1f else 0f,
        animationSpec = MaterialTheme.motionScheme.slowEffectsSpec(),
        label = "menu option",
    )
    val accent = MaterialTheme.colorScheme.primary
    val highlight = accent.copy(alpha = PickedHighlightAlpha)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = OptionInset)
            .clip(shape)
            .drawBehind { drawRect(highlight.copy(alpha = highlight.alpha * picked)) }
            .then(modifier)
            .sizeIn(minWidth = 112.dp, maxWidth = 280.dp, minHeight = 48.dp)
            .padding(horizontal = OptionPadding),
        horizontalArrangement = Arrangement.spacedBy(TickGap),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            painter = painterResource(R.drawable.ic_check),
            contentDescription = null,
            tint = lerp(colors.leadingIconColor, accent, picked),
            modifier = Modifier
                .size(TickSize)
                .graphicsLayer { alpha = picked },
        )
        Text(
            text = text,
            style = MaterialTheme.typography.bodyLarge,
            color = lerp(colors.textColor, accent, picked),
        )
    }
}

/** The sections, the order, which of the collection's show. */
private const val GROUPS = 3

/** Raised over the list like a dialog: Material's menus' level hardly shows over a picture. */
private val MenuElevation = 6.dp
private val OptionInset = 4.dp

/** How much of the accent a picked option's highlight has: enough to show in both themes, the text over it clear. */
private const val PickedHighlightAlpha = 0.16f
private val OptionPadding = 12.dp
private val TickSize = 20.dp
private val TickGap = 12.dp

/** Where an option's text starts, past its tick's room: the titles start there too. */
private val TextStart = OptionInset + OptionPadding + TickSize + TickGap

private val MainListGrouping.labelRes: Int
    @StringRes get() = when (this) {
        MainListGrouping.SOURCE -> R.string.list_group_source
        MainListGrouping.TYPE -> R.string.list_group_type
        MainListGrouping.NONE -> R.string.list_group_none
    }

private val MainListSort.labelRes: Int
    @StringRes get() = when (this) {
        MainListSort.NEWEST -> R.string.list_sort_newest
        MainListSort.OLDEST -> R.string.list_sort_oldest
    }

private val CollectionFilter.labelRes: Int
    @StringRes get() = when (this) {
        CollectionFilter.ALL -> R.string.list_filter_all
        CollectionFilter.ON_PHONE -> R.string.list_filter_on_phone
    }
