package com.onthecrow.wallper.wallpapers.view

import androidx.annotation.StringRes
import android.os.Build
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.toOffset
import androidx.compose.ui.zIndex
import coil3.compose.AsyncImage
import com.onthecrow.nimbus.NimbusEffect
import com.onthecrow.nimbus.NimbusLayer
import com.onthecrow.nimbus.NimbusMotion
import com.onthecrow.nimbus.nimbus
import com.onthecrow.wallper.core.designsystem.R as DesignR
import com.onthecrow.wallper.core.designsystem.component.PicturePlaceholder
import com.onthecrow.wallper.core.model.BuiltInWallpaper
import com.onthecrow.wallper.wallpapers.model.WallpaperItem
import com.onthecrow.wallper.wallpapers.kit.R
import kotlin.math.roundToInt

/**
 * A wallpaper of the list; a tap makes it the active one, which glows round its edge ([activeGlow]). Over its
 * picture: what it is (bottom right). It has no actions of its own: the main list's are in its toolbar, for the
 * cards selected there.
 *
 * With [selected] it is a choice (the main list while some are selected, a group's members): a tap toggles
 * it, and a chosen one is tinted in the accent colour with a check in the middle.
 *
 * A catalog video not downloaded yet is no choice: a download icon in the middle, ringed by its progress while
 * it downloads ([CatalogDownloadMark]); a tap downloads it, or asks whether to stop.
 *
 * @param marksActive the glow round the active one; not where the list only offers a choice (a group's members).
 * @param showsCollection the «Collection» label of a catalog video; the main list's section says it instead.
 */
@Composable
fun WallpaperCard(
    wallpaper: WallpaperItem,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    selected: Boolean? = null,
    marksActive: Boolean = true,
    showsCollection: Boolean = true,
) {
    val haptics = LocalHapticFeedback.current
    val isMarked = marksActive && wallpaper.isActive
    val primary = MaterialTheme.colorScheme.primary
    val tertiary = MaterialTheme.colorScheme.tertiary
    val accent = remember(primary) { primary.vivid() }
    val contrast = remember(tertiary) { tertiary.vivid() }
    val activeDescription = stringResource(R.string.active_wallpaper)
    Card(
        onClick = {
            haptics.performHapticFeedback(HapticFeedbackType.Confirm)
            onClick()
        },
        shape = CardShape,
        modifier = modifier
            // Over its neighbours, which its glow reaches.
            .zIndex(if (isMarked) 1f else 0f)
            .activeGlow(isMarked, accent, contrast)
            // The glow draws itself anew every frame while it shows; the card is in a layer of its own, so that
            // its picture, buttons and labels aren't recorded again with it.
            .graphicsLayer()
            .semantics { if (isMarked) stateDescription = activeDescription },
    ) {
        Box(modifier = Modifier.fillMaxSize()) {
            WallpaperPicture(wallpaper, Modifier.matchParentSize())
            if (!wallpaper.isDownloaded) {
                CatalogDownloadMark(wallpaper.download)
            } else if (selected != null) {
                SelectionMark(selected)
            }
            // It shades its corner behind it.
            KindLabel(wallpaper, showsCollection)
        }
    }
}

/** The pencil of a wallpaper: its editor, or a built-in's settings. */
@Composable
private fun EditButton(wallpaper: WallpaperItem, onClick: () -> Unit) {
    IconButton(onClick = onClick, colors = IconButtonDefaults.iconButtonColors(contentColor = ActionColor)) {
        Icon(
            painter = painterResource(DesignR.drawable.ic_edit),
            contentDescription = stringResource(if (wallpaper.builtIn != null) R.string.settings else DesignR.string.edit),
        )
    }
}

/** The pencil top right over its corner's shade, for what can be edited: a series' member row. */
@Composable
fun BoxScope.CornerEditButton(wallpaper: WallpaperItem, onClick: () -> Unit) {
    if (!wallpaper.isEditable) return
    Box(
        modifier = Modifier
            .align(Alignment.TopEnd)
            .cornerShade(Alignment.TopEnd),
    ) {
        EditButton(wallpaper, onClick)
    }
}

/**
 * The wallpaper's picture, scaled to fill and cut evenly on the sides that don't fit. Until it is there (a
 * built-in's preview or a series' picture is made in the background) or where it can't be read, the
 * [PicturePlaceholder].
 */
@Composable
fun WallpaperPicture(wallpaper: WallpaperItem, modifier: Modifier = Modifier) {
    val picturePath = wallpaper.picturePath
    // A file that is there already is read in a frame or two, which the icon would only flash in; one that was
    // waited for takes the icon's place when it is drawn.
    var isDrawn by remember { mutableStateOf(picturePath != null) }
    val showsPlaceholder = picturePath == null || !isDrawn
    Box(modifier = modifier) {
        if (showsPlaceholder || wallpaper.isPictureMade) {
            // A video not downloaded has its download icon in the middle.
            PicturePlaceholder(Modifier.matchParentSize(), showsIcon = showsPlaceholder && wallpaper.isDownloaded)
        }
        if (picturePath != null) {
            AsyncImage(
                modifier = Modifier.fillMaxSize(),
                model = picturePath,
                contentScale = ContentScale.Crop,
                contentDescription = null,
                onSuccess = { isDrawn = true },
                onError = { isDrawn = false },
            )
        }
    }
}

/**
 * What the wallpaper is ([labelRes]), bottom right of a card or a row, over the corner's shade. A catalog video
 * says so first ([showsCollection]), and once downloaded how it is kept too.
 */
@Composable
fun BoxScope.KindLabel(wallpaper: WallpaperItem, showsCollection: Boolean = true) {
    Row(
        modifier = Modifier
            .align(Alignment.BottomEnd)
            .cornerShade(Alignment.BottomEnd)
            .padding(8.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        // Only while it is in the catalog: one taken out of it is the user's like any other.
        if (showsCollection && wallpaper.catalog != null) {
            WallpaperLabel(text = stringResource(R.string.collection), isOutlined = false)
        }
        if (wallpaper.isDownloaded) {
            WallpaperLabel(text = stringResource(wallpaper.labelRes()), isOutlined = wallpaper.isOptimised)
        }
    }
}

/**
 * Shades the card's corner behind an element aligned there with [alignment], so that light content stays
 * readable on a bright picture: an elliptic gradient from the corner, [ShadeSpread] times the element's
 * size with its padding.
 */
private fun Modifier.cornerShade(alignment: Alignment): Modifier = drawBehind {
    val corner = alignment.align(IntSize.Zero, IntSize(size.width.roundToInt(), size.height.roundToInt()), layoutDirection)
        .toOffset()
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

/** A chosen card: the accent colour over the picture and a check in the middle; both fade in and out. */
@Composable
private fun BoxScope.SelectionMark(selected: Boolean) {
    val alpha by animateFloatAsState(targetValue = if (selected) 1f else 0f, label = "selection")
    // Nothing of it is there while nothing of it shows: the main list has it on every card.
    val isShown by remember { derivedStateOf { alpha > 0f } }
    if (!selected && !isShown) return
    Box(
        modifier = Modifier
            .matchParentSize()
            .graphicsLayer { this.alpha = alpha }
            .background(MaterialTheme.colorScheme.primary.copy(alpha = SelectionTintAlpha)),
    )
    Icon(
        painter = painterResource(R.drawable.ic_check),
        contentDescription = if (selected) stringResource(R.string.group_picked) else null,
        modifier = Modifier
            .align(Alignment.Center)
            .graphicsLayer {
                this.alpha = alpha
                scaleX = 0.6f + 0.4f * alpha
                scaleY = 0.6f + 0.4f * alpha
            }
            .size(56.dp)
            .background(MaterialTheme.colorScheme.primary, CircleShape)
            .padding(12.dp),
        tint = MaterialTheme.colorScheme.onPrimary,
    )
}

/**
 * Nimbus round the active card, as round the connect button of OnthecrowVPN: two layers of spikes turning
 * opposite ways, in the theme's accent and the colour that sets it off, its tertiary, both at full strength
 * ([vivid]: the theme's tones are pastel in the dark theme, and a glow in them is white). It follows the
 * card's shape and fills it, under the card. Nimbus needs API 26: older devices show no glow. Off, it isn't
 * drawn at all.
 */
private fun Modifier.activeGlow(isActive: Boolean, accent: Color, contrast: Color): Modifier {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return this
    return nimbus(
        shape = CardShape,
        active = isActive,
        // Back to front: the tertiary behind, the accent over it.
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
    return Color.hsv(hsv[0], hsv[1].coerceAtLeast(VividSaturation), hsv[2].coerceAtLeast(VividValue))
}

/** What the wallpaper is: a group, a built-in's kind, or how the user's media is kept, as it was or optimised. */
@StringRes
private fun WallpaperItem.labelRes(): Int = when {
    isGroup -> R.string.series
    builtIn == BuiltInWallpaper.BLACK_HOLE -> R.string.animation_3d
    builtIn == BuiltInWallpaper.STARRY_NIGHT -> R.string.animation_2d
    isOptimised -> R.string.optimised
    else -> R.string.original
}

/**
 * A pill like a Material chip, smaller than Material's chips go (20 dp high): filled, or [isOutlined] for
 * an optimised video. Only a label: taps reach the card.
 */
@Composable
private fun WallpaperLabel(text: String, isOutlined: Boolean, modifier: Modifier = Modifier) {
    Text(
        text = text,
        modifier = modifier
            .then(
                if (isOutlined) {
                    Modifier.border(1.dp, LabelColor, CircleShape)
                } else {
                    Modifier.background(LabelColor, CircleShape)
                }
            )
            .padding(horizontal = 6.dp, vertical = 2.dp),
        color = if (isOutlined) LabelColor else LabelOnFilledColor,
        style = MaterialTheme.typography.labelSmall,
    )
}

/**
 * Material palette, muted: grey 400 for the actions, grey 100 for the label and grey 900 for the text on the
 * filled one.
 */
private val ActionColor = Color(0xFFBDBDBD)
private val LabelColor = Color(0xFFF5F5F5)
private val LabelOnFilledColor = Color(0xFF212121)

/** How long the glow takes to come or go when another wallpaper becomes the active one. */
private const val GlowMillis = 700

/** The card's shape, which the glow follows: Material's default for cards. */
private val CardShape = RoundedCornerShape(12.dp)

/** The least saturation and value of the glow's colours ([vivid]). */
private const val VividSaturation = 0.7f
private const val VividValue = 0.9f

/** How much of the accent colour covers a chosen card. */
private const val SelectionTintAlpha = 0.45f

/** How far a corner's shade reaches, in sizes of the element there, and how it fades. */
private const val ShadeSpread = 2f
private val ShadeStops = arrayOf(
    0f to Color.Black.copy(alpha = 0.425f),
    0.6f to Color.Black.copy(alpha = 0.275f),
    1f to Color.Transparent,
)

@Preview(widthDp = 200, heightDp = 200)
@Composable
private fun WallpaperCardPreview() {
    WallpaperCard(
        wallpaper = WallpaperItem(0, null, isActive = true),
        onClick = {},
    )
}

@Preview(widthDp = 200, heightDp = 200)
@Composable
private fun SelectedWallpaperCardPreview() {
    WallpaperCard(
        wallpaper = WallpaperItem(0, null, isActive = false),
        onClick = {},
        selected = true,
    )
}

@Preview(widthDp = 200, heightDp = 200)
@Composable
private fun BuiltInWallpaperCardPreview() {
    WallpaperCard(
        wallpaper = WallpaperItem(0, null, isActive = false, builtIn = BuiltInWallpaper.BLACK_HOLE),
        onClick = {},
    )
}
