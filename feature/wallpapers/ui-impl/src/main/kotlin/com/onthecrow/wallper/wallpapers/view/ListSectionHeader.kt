package com.onthecrow.wallper.wallpapers.view

import androidx.annotation.StringRes
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.onthecrow.wallper.wallpapers.model.ListSection
import com.onthecrow.wallper.wallpapers.ui.R

/**
 * How far a title's letters are under its top: its padding, and half of what its touch target is taller than
 * its line. A list that begins with a title begins that much higher, so that the letters are where a card's
 * top edge would be.
 */
internal val SectionTitleLead = 8.dp + (48.dp - 20.dp) / 2

/**
 * A section's title across the main list, as the settings have theirs: in the accent colour, a heading for
 * screen readers. A tap folds the section away or brings it back, its chevron turning to point at the cards or
 * away. How the list is ordered and filtered is the app bar's ([ListViewMenu]).
 */
@Composable
internal fun ListSectionHeader(
    section: ListSection,
    isCollapsed: Boolean,
    onToggle: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(top = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        SectionTitle(
            title = stringResource(section.titleRes),
            isCollapsed = isCollapsed,
            onClick = onToggle,
        )
    }
}

/** The title and its chevron, one button: pointing down at the cards, or to the side while they are folded away. */
@Composable
private fun SectionTitle(title: String, isCollapsed: Boolean, onClick: () -> Unit) {
    val turn by animateFloatAsState(targetValue = if (isCollapsed) -90f else 0f, label = "section chevron")
    val state = stringResource(if (isCollapsed) R.string.list_section_collapsed else R.string.list_section_expanded)
    val action = stringResource(if (isCollapsed) R.string.list_section_expand else R.string.list_section_collapse)
    Row(
        modifier = Modifier
            .clip(CircleShape)
            .clickable(onClickLabel = action, role = Role.Button, onClick = onClick)
            .semantics(mergeDescendants = true) {
                heading()
                stateDescription = state
            }
            .heightIn(min = 48.dp)
            .padding(start = 8.dp, end = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(2.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = title,
            color = MaterialTheme.colorScheme.primary,
            style = MaterialTheme.typography.titleSmall,
        )
        Icon(
            painter = painterResource(R.drawable.ic_expand_more),
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier
                .size(20.dp)
                .graphicsLayer { rotationZ = turn },
        )
    }
}

/**
 * Across the grid where the user's own wallpapers would be, while there are none: says where they come from,
 * as the «+» dialog's option does, and a tap opens it.
 */
@Composable
internal fun NoneOfMineCard(onClick: () -> Unit, modifier: Modifier = Modifier) {
    Surface(
        onClick = onClick,
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        modifier = modifier.fillMaxWidth(),
    ) {
        Row(
            horizontalArrangement = Arrangement.spacedBy(16.dp),
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(16.dp),
        ) {
            Icon(
                painter = painterResource(R.drawable.ic_add_photo),
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(40.dp),
            )
            Column {
                Text(
                    text = stringResource(R.string.list_none_title),
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Text(
                    text = stringResource(R.string.list_none_text),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

private val ListSection.titleRes: Int
    @StringRes get() = when (this) {
        ListSection.MINE -> R.string.list_section_mine
        ListSection.COLLECTION -> R.string.list_section_collection
        ListSection.SERIES -> R.string.list_section_series
        ListSection.VIDEOS -> R.string.list_section_videos
        ListSection.PICTURES -> R.string.list_section_pictures
        ListSection.ANIMATIONS -> R.string.list_section_animations
        ListSection.OFFERS -> R.string.list_section_offers
    }

@Preview
@Composable
private fun ListSectionHeaderPreview() {
    Column {
        ListSectionHeader(ListSection.MINE, isCollapsed = false, onToggle = {})
        ListSectionHeader(ListSection.COLLECTION, isCollapsed = true, onToggle = {})
        NoneOfMineCard(onClick = {})
    }
}
