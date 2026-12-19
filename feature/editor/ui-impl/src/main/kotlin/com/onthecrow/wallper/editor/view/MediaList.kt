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
import androidx.compose.material3.Surface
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
import com.onthecrow.wallper.editor.ui.R

/**
 * The editor ([content]) and, beside it, the list of the media it has open ([list]): opened, the editor moves
 * aside to the left by the list's width and is shaded as under a dialog, and the list comes in from the right
 * edge; a tap on what is left of the editor closes it ([onClose]). Only layers move: the editor is laid out
 * once, at the full width. The list is as wide as a card of the main list and its padding.
 */
@Composable
internal fun MediaListHost(
    isOpen: Boolean,
    onClose: () -> Unit,
    list: @Composable () -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    val progress = animateFloatAsState(
        targetValue = if (isOpen) 1f else 0f,
        animationSpec = tween(MediaListDefaults.DURATION_MS, easing = FastOutSlowInEasing),
        label = "media list",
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

/** A media of the editor as the list shows it. */
internal data class MediaListItem(
    val id: Int,
    /** Null while it is being copied, or where no picture could be made of it. */
    val thumbnailPath: String?,
    val isReady: Boolean,
    /** Null for a picture: it is always kept as it is. */
    val isOptimised: Boolean?,
    val isEdited: Boolean,
)

/**
 * The editor's media in a column of cards like the main list's: the one on screen glows, a tap shows another,
 * a card's cross takes its media out of the editor (not the last one: [canRemove]), and a card at the end adds
 * more (new wallpapers only: [onAddClick]).
 */
@Composable
internal fun MediaList(
    items: List<MediaListItem>,
    currentId: Int,
    canRemove: Boolean,
    onItemClick: (Int) -> Unit,
    onRemoveClick: (Int) -> Unit,
    onAddClick: (() -> Unit)?,
    modifier: Modifier = Modifier,
) {
    Surface(modifier = modifier.fillMaxSize(), color = MaterialTheme.colorScheme.surfaceContainerLow) {
        val bars = WindowInsets.systemBars.asPaddingValues()
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(
                start = MediaListDefaults.Padding,
                end = MediaListDefaults.Padding,
                top = bars.calculateTopPadding() + MediaListDefaults.Padding,
                bottom = bars.calculateBottomPadding() + MediaListDefaults.Padding,
            ),
            verticalArrangement = Arrangement.spacedBy(MediaListDefaults.Padding),
        ) {
            items(items, key = { it.id }) { item ->
                MediaCard(
                    item = item,
                    isCurrent = item.id == currentId,
                    onClick = { onItemClick(item.id) },
                    onRemoveClick = { onRemoveClick(item.id) }.takeIf { canRemove },
                    modifier = Modifier
                        .fillMaxWidth()
                        .aspectRatio(1f)
                        .animateItem(),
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
    item: MediaListItem,
    isCurrent: Boolean,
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
            .currentGlow(isCurrent, accent, contrast)
            // The glow draws itself anew every frame; the card is in a layer of its own under it.
            .graphicsLayer()
            .semantics {
                selected = isCurrent
                if (isCurrent) contentDescription = currentDescription
            },
    ) {
        Box(Modifier.fillMaxSize().background(PlaceholderColor)) {
            if (item.thumbnailPath != null) {
                AsyncImage(
                    model = item.thumbnailPath,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
            }
            if (!item.isReady) {
                CircularProgressIndicator(Modifier.align(Alignment.Center).size(32.dp), color = LabelColor, strokeWidth = 3.dp)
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
            if (item.isReady) {
                CornerLabel(Alignment.BottomEnd) {
                    val isOptimised = item.isOptimised == true
                    MediaLabel(
                        text = stringResource(if (isOptimised) R.string.editor_optimised else R.string.editor_original),
                        isOutlined = isOptimised,
                    )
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
        activationSpec = tween(GlowMillis),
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

    /** A card of the main list's two columns on a screen [screenWidth] wide, and the padding on both its sides. */
    fun listWidth(screenWidth: Dp): Dp = (screenWidth - Padding * 3) / 2 + Padding * 2
}

/** The main list's card shape and colours. */
private val CardShape = RoundedCornerShape(12.dp)
private val PlaceholderColor = Color(0xFF050507)
private val ActionColor = Color(0xFFBDBDBD)
private val LabelColor = Color(0xFFF5F5F5)
private val LabelOnFilledColor = Color(0xFF212121)
private const val GlowMillis = 700
private const val ShadeSpread = 2f
private val ShadeStops = arrayOf(
    0f to Color.Black.copy(alpha = 0.85f),
    0.6f to Color.Black.copy(alpha = 0.55f),
    1f to Color.Transparent,
)
