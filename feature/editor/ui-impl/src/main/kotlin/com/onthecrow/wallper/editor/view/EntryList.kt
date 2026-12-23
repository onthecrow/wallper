package com.onthecrow.wallper.editor.view

import android.os.Build
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import coil3.compose.AsyncImage
import com.onthecrow.nimbus.NimbusEffect
import com.onthecrow.nimbus.NimbusLayer
import com.onthecrow.nimbus.NimbusMotion
import com.onthecrow.nimbus.nimbus
import com.onthecrow.wallper.core.designsystem.component.PicturePlaceholder
import com.onthecrow.wallper.editor.EditorEntry
import com.onthecrow.wallper.editor.ui.R

/**
 * The editor's page ([content]) and, beside it, the list of the wallpapers it has open ([list]): opened, the editor moves
 * aside to the left by the list's width and is shaded as under a dialog, and the list comes in from the right
 * edge; a tap on what is left of the editor closes it ([onClose]). Only layers move: the editor is laid out
 * once, at the full width. The list is as wide as a card of the main list and its padding.
 */
@Composable
internal fun EntryListHost(
    isOpen: Boolean,
    onClose: () -> Unit,
    list: @Composable () -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    val progress = animateFloatAsState(
        targetValue = if (isOpen) 1f else 0f,
        animationSpec = tween(MediaListDefaults.DURATION_MS, easing = FastOutSlowInEasing),
        label = "entry list",
    )
    // The list is there only while any of it shows.
    val isListShown by remember { derivedStateOf { progress.value > 0f } }
    val closeDescription = stringResource(R.string.editor_list_close)
    BoxWithConstraints(modifier.fillMaxSize()) {
        val listWidth = MediaListDefaults.listWidth(maxWidth)
        val listWidthPx = with(LocalDensity.current) { listWidth.toPx() }
        // The list is at the end edge: the editor moves towards the start.
        val towardsStart = if (LocalLayoutDirection.current == LayoutDirection.Rtl) 1f else -1f
        Box(Modifier.fillMaxSize().graphicsLayer { translationX = towardsStart * listWidthPx * progress.value }) {
            content()
            Box(
                Modifier
                    .matchParentSize()
                    .drawBehind { drawRect(Color.Black, alpha = MediaListDefaults.SCRIM_ALPHA * progress.value) }
                    // Open, it takes every touch: nothing under it is used meanwhile.
                    .then(
                        if (isOpen) {
                            Modifier
                                .pointerInput(onClose) { detectTapGestures { onClose() } }
                                .semantics {
                                    contentDescription = closeDescription
                                    role = Role.Button
                                    onClick { onClose(); true }
                                }
                        } else {
                            Modifier
                        }
                    ),
            )
        }
        if (isOpen || isListShown) {
            Box(
                Modifier
                    .align(Alignment.CenterEnd)
                    .width(listWidth)
                    .fillMaxHeight()
                    .graphicsLayer { translationX = -towardsStart * listWidthPx * (1f - progress.value) },
            ) {
                list()
            }
        }
    }
}

/**
 * The editor's wallpapers in a column of cards like the main list's: the one on screen glows, a tap shows
 * another, a card's cross takes its wallpaper out of the editor (not the last one: [canRemove]), and a card at
 * the end adds more (where a page can: [onAddClick]).
 *
 * The glow reaches past the list, over the page beside it, and would be cut off at once when the list, closed,
 * leaves the composition. So it goes out as the list goes ([isOpen] false from the moment it starts to close),
 * in the time and with the easing the list slides away with, and is gone when the list is.
 */
@Composable
internal fun EntryList(
    entries: List<EditorEntry>,
    currentKey: String?,
    isOpen: Boolean,
    canRemove: Boolean,
    onEntryClick: (String) -> Unit,
    onRemoveClick: (String) -> Unit,
    onAddClick: (() -> Unit)?,
    onOutsideTap: () -> Unit,
    modifier: Modifier = Modifier,
) {
    // Not a Surface, which clips to its bounds: the glow of the card on screen reaches past the list's edge, over
    // the page beside it.
    BoxWithConstraints(modifier = modifier.fillMaxSize().background(MaterialTheme.colorScheme.surfaceContainerLow)) {
        val bars = WindowInsets.systemBars.asPaddingValues()
        // A scrolling column clips what it draws to 30 dp beside it, and cut the glow off along a straight line.
        // So the column is wider than the list by the glow's reach, towards the page, with its cards where they
        // were: the clip is where the glow has ended.
        val reach = (maxWidth - MediaListDefaults.Padding * 2) * MediaListDefaults.GLOW_REACH
        val isRtl = LocalLayoutDirection.current == LayoutDirection.Rtl
        LazyColumn(
            modifier = Modifier
                .fillMaxHeight()
                .layout { measurable, constraints ->
                    val extra = reach.roundToPx()
                    val width = constraints.maxWidth + extra
                    val placeable = measurable.measure(constraints.copy(minWidth = width, maxWidth = width))
                    layout(constraints.maxWidth, placeable.height) { placeable.placeRelative(-extra, 0) }
                }
                // That part of the column is over the page: a tap there is a tap beside the list.
                .pointerInput(onOutsideTap, reach, isRtl) {
                    detectTapGestures { tap ->
                        val extra = reach.toPx()
                        val isBeside = if (isRtl) tap.x > size.width - extra else tap.x < extra
                        if (isBeside) onOutsideTap()
                    }
                },
            contentPadding = PaddingValues(
                start = MediaListDefaults.Padding + reach,
                end = MediaListDefaults.Padding,
                top = bars.calculateTopPadding() + MediaListDefaults.Padding,
                bottom = bars.calculateBottomPadding() + MediaListDefaults.Padding,
            ),
            verticalArrangement = Arrangement.spacedBy(MediaListDefaults.Padding),
        ) {
            items(entries, key = { it.key }) { entry ->
                val isCurrent = entry.key == currentKey
                MediaCard(
                    item = entry,
                    isCurrent = isCurrent,
                    glows = isOpen,
                    onClick = { onEntryClick(entry.key) },
                    onRemoveClick = { onRemoveClick(entry.key) }.takeIf { canRemove },
                    modifier = Modifier
                        .fillMaxWidth()
                        .aspectRatio(1f)
                        // The glow of a card that fades would be cut to the card's bounds, as in the main list.
                        .then(
                            if (isCurrent) Modifier.animateItem(fadeInSpec = null, fadeOutSpec = null) else Modifier.animateItem()
                        ),
                )
            }
            if (onAddClick != null) {
                item(key = "add") {
                    AddCard(
                        onClick = onAddClick,
                        modifier = Modifier
                            .fillMaxWidth()
                            .aspectRatio(1f)
                            .animateItem(),
                    )
                }
            }
        }
    }
}

@Composable
private fun MediaCard(
    item: EditorEntry,
    isCurrent: Boolean,
    glows: Boolean,
    onClick: () -> Unit,
    onRemoveClick: (() -> Unit)?,
    modifier: Modifier = Modifier,
) {
    val primary = MaterialTheme.colorScheme.primary
    val tertiary = MaterialTheme.colorScheme.tertiary
    val accent = remember(primary) { primary.vivid() }
    val contrast = remember(tertiary) { tertiary.vivid() }
    val currentDescription = stringResource(R.string.editor_list_current)
    Card(
        onClick = onClick,
        shape = CardShape,
        modifier = modifier
            // Over its neighbours, which its glow reaches.
            .zIndex(if (isCurrent) 1f else 0f)
            .currentGlow(isCurrent && glows, accent, contrast)
            // The glow draws itself anew every frame; the card is in a layer of its own under it.
            .graphicsLayer()
            .semantics {
                selected = isCurrent
                if (isCurrent) contentDescription = currentDescription
            },
    ) {
        Box(Modifier.fillMaxSize()) {
            // A media still being copied has its progress in the middle.
            PicturePlaceholder(Modifier.matchParentSize(), showsIcon = item.picturePath == null && item.isReady)
            if (item.picturePath != null) {
                AsyncImage(
                    model = item.picturePath,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
            }
            if (!item.isReady) {
                CircularProgressIndicator(
                    modifier = Modifier.align(Alignment.Center).size(32.dp),
                    color = if (item.picturePath == null) MaterialTheme.colorScheme.onSecondaryContainer else LabelColor,
                    strokeWidth = 3.dp,
                )
            }
            if (onRemoveClick != null) {
                Box(Modifier.align(Alignment.TopEnd).cornerShade(Alignment.TopEnd)) {
                    IconButton(onClick = onRemoveClick, colors = IconButtonDefaults.iconButtonColors(contentColor = ActionColor)) {
                        Icon(painter = painterResource(R.drawable.ic_close), contentDescription = stringResource(R.string.editor_list_remove))
                    }
                }
            }
            if (item.isEdited) {
                CornerLabel(Alignment.BottomStart) {
                    MediaLabel(text = stringResource(R.string.editor_list_edited), isOutlined = true)
                }
            }
            val label = item.label
            if (item.isReady && label != null) {
                CornerLabel(Alignment.BottomEnd) {
                    MediaLabel(text = label, isOutlined = item.isLabelOutlined)
                }
            }
        }
    }
}

/** The list's last card: more media from the gallery. */
@Composable
private fun AddCard(onClick: () -> Unit, modifier: Modifier = Modifier) {
    val description = stringResource(R.string.editor_list_add)
    OutlinedCard(onClick = onClick, shape = CardShape, modifier = modifier.semantics { contentDescription = description }) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Icon(
                painter = painterResource(R.drawable.ic_add),
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(40.dp),
            )
        }
    }
}

@Composable
private fun BoxScope.CornerLabel(alignment: Alignment, content: @Composable () -> Unit) {
    Box(
        Modifier
            .align(alignment)
            .cornerShade(alignment)
            .padding(8.dp),
    ) {
        content()
    }
}

/** The main list's pill: filled, or [isOutlined]. Only a label: taps reach the card. */
@Composable
private fun MediaLabel(text: String, isOutlined: Boolean, modifier: Modifier = Modifier) {
    Text(
        text = text,
        modifier = modifier
            .then(if (isOutlined) Modifier.border(1.dp, LabelColor, CircleShape) else Modifier.background(LabelColor, CircleShape))
            .padding(horizontal = 6.dp, vertical = 2.dp),
        color = if (isOutlined) LabelColor else LabelOnFilledColor,
        style = MaterialTheme.typography.labelSmall,
    )
}

/** Shades the card's corner behind an element aligned there, as the main list's cards do. */
private fun Modifier.cornerShade(alignment: Alignment): Modifier = drawBehind {
    val corner = when (alignment) {
        Alignment.TopEnd -> Offset(if (layoutDirection == LayoutDirection.Rtl) 0f else size.width, 0f)
        Alignment.BottomStart -> Offset(if (layoutDirection == LayoutDirection.Rtl) size.width else 0f, size.height)
        else -> Offset(if (layoutDirection == LayoutDirection.Rtl) 0f else size.width, size.height)
    }
    val radiusX = size.width * ShadeSpread
    val radiusY = size.height * ShadeSpread
    // A circle squeezed into an ellipse: radial gradients are circles.
    scale(scaleX = 1f, scaleY = radiusY / radiusX, pivot = corner) {
        drawCircle(
            brush = Brush.radialGradient(*ShadeStops, center = corner, radius = radiusX),
            radius = radiusX,
            center = corner,
        )
    }
}

/**
 * Nimbus round the card of the media on screen, as round the main list's active card: two layers of spikes
 * turning opposite ways, in the theme's accent and its tertiary at full strength. Nimbus needs API 26: older
 * devices show no glow.
 */
private fun Modifier.currentGlow(isCurrent: Boolean, accent: Color, contrast: Color): Modifier {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return this
    return nimbus(
        shape = CardShape,
        active = isCurrent,
        layers = listOf(
            NimbusLayer(
                color = contrast,
                minSpikesCount = 4,
                maxSpikesCount = 7,
                maxPeakHeight = 0.12f,
                alpha = 0.75f,
                motionMode = NimbusMotion.RIGID,
                rotationSpeed = -0.15f,
            ),
            NimbusLayer(
                color = accent,
                minSpikesCount = 5,
                maxSpikesCount = 9,
                maxPeakHeight = 0.08f,
                alpha = 0.8f,
                motionMode = NimbusMotion.RIGID,
                rotationSpeed = 0.2f,
            ),
        ),
        collar = 2.dp,
        effect = NimbusEffect.GLOW,
        // As the list comes and goes: the glow is out when the list is.
        activationSpec = tween(MediaListDefaults.DURATION_MS, easing = FastOutSlowInEasing),
    )
}

/** The colour's hue at full strength, and light. */
private fun Color.vivid(): Color {
    val hsv = FloatArray(3)
    android.graphics.Color.colorToHSV(toArgb(), hsv)
    return Color.hsv(hsv[0], hsv[1].coerceAtLeast(0.7f), hsv[2].coerceAtLeast(0.9f))
}

internal object MediaListDefaults {
    const val DURATION_MS = 350

    /** As dark as the system makes what is behind a dialog. */
    const val SCRIM_ALPHA = 0.6f

    /** Around the cards and between them, as in the main list. */
    val Padding = 8.dp

    /**
     * How far the glow reaches from its card, in the card's widths: Nimbus draws to the tallest spike (0.12)
     * and 1.05 for the glow, of half the card's side, and its collar. A little more than that.
     */
    const val GLOW_REACH = 0.62f

    /** A card of the main list's two columns on a screen [screenWidth] wide, and the padding on both its sides. */
    fun listWidth(screenWidth: Dp): Dp = (screenWidth - Padding * 3) / 2 + Padding * 2
}

/** The main list's card shape and colours. */
private val CardShape = RoundedCornerShape(12.dp)
private val ActionColor = Color(0xFFBDBDBD)
private val LabelColor = Color(0xFFF5F5F5)
private val LabelOnFilledColor = Color(0xFF212121)
private const val ShadeSpread = 2f
private val ShadeStops = arrayOf(
    0f to Color.Black.copy(alpha = 0.425f),
    0.6f to Color.Black.copy(alpha = 0.275f),
    1f to Color.Transparent,
)
