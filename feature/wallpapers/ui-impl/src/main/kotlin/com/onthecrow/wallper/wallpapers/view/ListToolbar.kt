@file:OptIn(ExperimentalMaterial3ExpressiveApi::class)

package com.onthecrow.wallper.wallpapers.view

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FloatingToolbarDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import com.onthecrow.wallper.core.designsystem.component.suggest.SuggestState
import com.onthecrow.wallper.core.designsystem.component.suggest.suggest
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.onthecrow.wallper.core.designsystem.R as DesignR
import com.onthecrow.wallper.settings.domain.CollectionFilter
import com.onthecrow.wallper.settings.domain.MainListGrouping
import com.onthecrow.wallper.settings.domain.MainListSort
import com.onthecrow.wallper.wallpapers.model.ListView
import com.onthecrow.wallper.wallpapers.ui.R

/** What the toolbar does for the selected wallpapers; a null one has no button: the selection has nothing for it. */
internal class SelectionActions(
    val onEdit: (() -> Unit)?,
    val onDelete: (() -> Unit)?,
    val onSelectAll: (() -> Unit)?,
    val onClear: () -> Unit,
)

/**
 * The main list's toolbar, floating at its bottom corner: as Material's horizontal one in its vibrant colours,
 * beside the «+» it is paired with, which stays in the corner. It has the list's view and the settings; while
 * wallpapers are selected ([selection] not null) their actions instead: edit, delete, select all, and a cross
 * that lets the selection go; an action the selection has nothing for has no button. One set turns into the other button by button ([Changing]), the toolbar only
 * getting wider or narrower with it.
 *
 * The toolbar is drawn here, in Material's shape, colours and sizes, beside Material's button for it. Material's
 * own toolbar sizes itself in ways that don't suit this one: with a button of its own it is as wide as both need,
 * and reaches past the screen's edges where that doesn't fit; and it animates its own size, which made it taller
 * for a moment as the sets changed, and left it wide after the wider set had gone. Here the «+» always has its
 * room and the toolbar takes what is left: its buttons scroll in it.
 *
 * Over the «+», while the list is scrolled away from its top ([showsScrollToTop]), a smaller round button in the
 * toolbar's colours takes it back there: it grows out of nothing and back, moving nothing else.
 */
@Composable
internal fun ListToolbar(
    view: ListView,
    selection: SelectionActions?,
    onAddClick: () -> Unit,
    onSettingsClick: () -> Unit,
    onGroupingPick: (MainListGrouping) -> Unit,
    onSortPick: (MainListSort) -> Unit,
    onFilterPick: (CollectionFilter) -> Unit,
    showsScrollToTop: Boolean,
    onScrollToTop: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier, horizontalAlignment = Alignment.End) {
    val colors = FloatingToolbarDefaults.vibrantFloatingToolbarColors()
    val motion = MaterialTheme.motionScheme
    AnimatedVisibility(
        visible = showsScrollToTop,
        // Centred over the «+», the toolbar's gap above the toolbar's top.
        modifier = Modifier.padding(end = (FabSize - ScrollToTopSize) / 2, bottom = FabGap),
        enter = scaleIn(motion.defaultSpatialSpec()) + fadeIn(motion.defaultEffectsSpec()),
        exit = scaleOut(motion.defaultEffectsSpec()) + fadeOut(motion.defaultEffectsSpec()),
    ) {
        Surface(
            onClick = onScrollToTop,
            modifier = Modifier.size(ScrollToTopSize),
            shape = CircleShape,
            color = colors.toolbarContainerColor,
            contentColor = colors.toolbarContentColor,
            shadowElevation = FloatingToolbarDefaults.ContainerExpandedElevationWithFab,
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    painter = painterResource(R.drawable.ic_arrow_upward),
                    contentDescription = stringResource(R.string.scroll_to_top),
                )
            }
        }
    }
    Row(
        horizontalArrangement = Arrangement.spacedBy(FabGap),
        verticalAlignment = Alignment.CenterVertically,
    ) {
    Surface(
        modifier = Modifier.weight(1f, fill = false),
        shape = FloatingToolbarDefaults.ContainerShape,
        color = colors.toolbarContainerColor,
        contentColor = colors.toolbarContentColor,
        shadowElevation = FloatingToolbarDefaults.ContainerExpandedElevationWithFab,
    ) {
        // The buttons a selection just let go of keep what they did while they leave, instead of going grey.
        val lastSelection = remember { arrayOfNulls<SelectionActions>(1) }
        if (selection != null) lastSelection[0] = selection
        val actions = selection ?: lastSelection[0]
        val isSelecting = selection != null
        Row(
            modifier = Modifier
                .height(ToolbarHeight)
                .horizontalScroll(rememberScrollState())
                .padding(FloatingToolbarDefaults.ContentPadding),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Changing(visible = isSelecting && actions?.onEdit != null) {
                ToolbarButton(DesignR.drawable.ic_edit, stringResource(DesignR.string.edit), actions?.onEdit)
            }
            Changing(visible = isSelecting && actions?.onDelete != null) {
                ToolbarButton(DesignR.drawable.ic_delete, stringResource(DesignR.string.delete), actions?.onDelete)
            }
            Changing(visible = !isSelecting) {
                ListViewMenu(
                    view = view,
                    onGroupingPick = onGroupingPick,
                    onSortPick = onSortPick,
                    onFilterPick = onFilterPick,
                )
            }
            Changing(visible = !isSelecting) {
                ToolbarButton(DesignR.drawable.ic_settings, stringResource(R.string.settings), onSettingsClick)
            }
            Changing(visible = isSelecting && actions?.onSelectAll != null) {
                ToolbarButton(
                    icon = R.drawable.ic_select_all,
                    description = stringResource(R.string.select_all),
                    onClick = actions?.onSelectAll,
                    modifier = Modifier.suggest(
                        SuggestState(
                            key = "list_select_all",
                            title = stringResource(R.string.select_all),
                            text = stringResource(R.string.suggest_select_all_text),
                            lifts = false,
                            shape = CircleShape,
                        ),
                    ),
                )
            }
            Changing(visible = isSelecting) {
                ToolbarButton(R.drawable.ic_selection_clear, stringResource(R.string.clear_selection), actions?.onClear)
            }
        }
    }
    // On its own it is as large as it is allowed to be: Material's toolbar sizes the one it is given.
    FloatingToolbarDefaults.VibrantFloatingActionButton(onClick = onAddClick, modifier = Modifier.size(FabSize)) {
        Icon(
            painter = painterResource(DesignR.drawable.ic_plus),
            contentDescription = stringResource(R.string.add_wallpaper),
        )
    }
    }
    }
}

/**
 * A button of one of the toolbar's two sets: it comes and goes by its width alone, fading, so that the toolbar
 * only ever gets wider or narrower as one set turns into the other.
 */
@Composable
private fun RowScope.Changing(visible: Boolean, content: @Composable () -> Unit) {
    val motion = MaterialTheme.motionScheme
    AnimatedVisibility(
        visible = visible,
        enter = expandHorizontally(motion.defaultEffectsSpec(), expandFrom = Alignment.CenterHorizontally) +
            fadeIn(motion.defaultEffectsSpec()),
        exit = shrinkHorizontally(motion.defaultEffectsSpec(), shrinkTowards = Alignment.CenterHorizontally) +
            fadeOut(motion.defaultEffectsSpec()),
    ) {
        content()
    }
}

/** Material's floating toolbar. */
private val ToolbarHeight = 64.dp

/** Between the toolbar and the «+», as Material's paired ones have it. */
private val FabGap = 8.dp

/** Material's floating action button. */
private val FabSize = 56.dp

/** Material's small floating action button. */
private val ScrollToTopSize = 40.dp

/**
 * A button without an [onClick] is one on its way out, its action gone with what it was for: it does nothing,
 * and looks as it did.
 */
@Composable
private fun ToolbarButton(icon: Int, description: String, onClick: (() -> Unit)?, modifier: Modifier = Modifier) {
    IconButton(onClick = { onClick?.invoke() }, modifier = modifier) {
        Icon(painter = painterResource(icon), contentDescription = description)
    }
}
