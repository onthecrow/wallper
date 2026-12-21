package com.onthecrow.wallper.core.designsystem.component.suggest

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.runtime.State
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.PathOperation
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import kotlinx.coroutines.launch
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.roundToIntRect
import androidx.compose.ui.unit.toSize

/**
 * A suggest: a bubble by an element saying how it is used, shown once ever while everything but the element
 * is dimmed. An element has one with [Modifier.suggest] or [Modifier.suggestWhen]; [SuggestHost] shows them, one
 * at a time. It knows nothing of the element or its screen.
 */
@Immutable
data class SuggestState(
    /** What it is remembered by, for good: never rename one. */
    val key: String,
    val title: String,
    val text: String,
    /** Of those that could come together the highest goes first; of equals the one that came first. */
    val priority: Int = 0,
    val touch: SuggestTouch = SuggestTouch.BLOCKED,
)

/** What a touch does while a suggest is on screen. A touch beside the element always closes it, and only that. */
enum class SuggestTouch {
    /** A touch on the element closes the suggest like one anywhere else: nothing under it is touched. */
    BLOCKED,

    /** The element takes its touches: it does what it does, and the suggest closes with the touch. */
    ELEMENT,

    /**
     * The element takes the touches that last, a hold and what follows it: the suggest stays until the element
     * withdraws it ([Modifier.suggestWhen]), so that the gesture it tells of can be made on it. A tap only closes the suggest.
     */
    ELEMENT_HOLD,
}

/**
 * The element has the suggest [state]: offered while the element is whole on screen, withdrawn when it isn't,
 * which also takes it off the screen. Nothing outside a
 * [SuggestHost] (a preview).
 */
fun Modifier.suggest(state: SuggestState): Modifier = suggestWhen(state) { true }

/**
 * As [suggest], only while [condition] says so: this is the element to say it by, nothing is over the screen,
 * the element isn't in the state the suggest leads to. Once it says no, the suggest is withdrawn, off the
 * screen too. It is read in composition, so what it reads says when to ask again; an element it says no for
 * pays nothing for the suggest.
 */
fun Modifier.suggestWhen(state: SuggestState, condition: () -> Boolean): Modifier = composed {
    val host = LocalSuggestHostState.current
    if (host != null && condition()) offered(host, state) else this
}

@Composable
private fun Modifier.offered(state: SuggestHostState, suggest: SuggestState): Modifier {
    val layer = rememberGraphicsLayer()
    val target = remember(state, suggest.key, layer) { SuggestTarget(suggest, layer) }
    SideEffect { target.suggest = suggest }
    var isOnScreen by remember { mutableStateOf(false) }
    DisposableEffect(state, target, isOnScreen) {
        if (isOnScreen) state.offer(target)
        onDispose { if (isOnScreen) state.withdraw(target) }
    }
    val current by state.queue.current.collectAsState()
    val touch = suggest.touch
    return this
        // While its suggest is on screen the element is drawn by the host, over the dimming, with all it draws
        // past its bounds (a glow, a shadow): here it is only recorded, each time it draws.
        .drawWithContent {
            if (state.lifted === target) {
                layer.record { this@drawWithContent.drawContent() }
            } else {
                drawContent()
            }
        }
        .onGloballyPositioned { coordinates ->
            val whole = Rect(coordinates.positionInWindow(), coordinates.size.toSize())
            val seen = coordinates.boundsInWindow()
            target.bounds = whole
            // Whole: not scrolled half away, nor cut by what it is in.
            isOnScreen = !whole.isEmpty && seen.width >= whole.width - 1f && seen.height >= whole.height - 1f
        }
        .then(
            if (current == suggest.key && touch != SuggestTouch.BLOCKED) {
                // Before the element itself: on the way down to it.
                Modifier.pointerInput(state, suggest.key, touch) {
                    awaitEachGesture {
                        awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                        if (touch == SuggestTouch.ELEMENT) {
                            state.queue.dismiss()
                        } else {
                            val up = withTimeoutOrNull(viewConfiguration.longPressTimeoutMillis) {
                                waitForUpOrCancellation(PointerEventPass.Initial)
                            }
                            // Lifted before it was a hold: the tap isn't the element's.
                            if (up != null) {
                                up.consume()
                                state.queue.dismiss()
                            }
                        }
                    }
                }
            } else {
                Modifier
            },
        )
}

/**
 * Shows the suggests of everything in [content], over it: around the whole app, so that the dimming covers the
 * screen. [memory] keeps which were shown.
 */
@Composable
fun SuggestHost(memory: SuggestMemory, modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    val state = remember(memory) { SuggestHostState(SuggestQueue(memory)) }
    LaunchedEffect(state) { state.queue.run() }
    CompositionLocalProvider(LocalSuggestHostState provides state) {
        Box(modifier.onGloballyPositioned { state.origin = it.positionInWindow() }) {
            content()
            SuggestOverlay(state)
        }
    }
}

/** The host around this composition; null outside one (a preview). */
internal val LocalSuggestHostState = staticCompositionLocalOf<SuggestHostState?> { null }

/** A [SuggestHost]'s suggests: what elements offer theirs to. */
@Stable
internal class SuggestHostState(val queue: SuggestQueue) {
    internal val targets = mutableStateMapOf<String, SuggestTarget>()

    /** The element the host draws over its dimming, in place of the element's own drawing; null for none. */
    var lifted by mutableStateOf<SuggestTarget?>(null)

    /** The host's corner in the window: the elements say where they are in the window. */
    internal var origin by mutableStateOf(Offset.Zero)

    internal fun offer(target: SuggestTarget) {
        targets[target.suggest.key] = target
        queue.offer(target.suggest.key, target.suggest.priority)
    }

    internal fun withdraw(target: SuggestTarget) {
        // Another element may have the same suggest by now.
        if (targets[target.suggest.key] !== target) return
        queue.withdraw(target.suggest.key)
        targets.remove(target.suggest.key)
    }
}

/** An element with a suggest: where it is, read while drawing and placing, so that the hole follows it. */
@Stable
internal class SuggestTarget(suggest: SuggestState, val layer: GraphicsLayer) {
    var suggest by mutableStateOf(suggest)
    var bounds by mutableStateOf(Rect.Zero)
}

@Composable
private fun SuggestOverlay(state: SuggestHostState) {
    val current by state.queue.current.collectAsState()
    val target = current?.let { state.targets[it] }
    // The one going away stays until it has faded.
    val progress = remember { Animatable(0f) }
    // The bubble's size apart from the fade: it comes with a bounce.
    val scale = remember { Animatable(SuggestDefaults.START_SCALE) }
    LaunchedEffect(target) {
        if (target != null) {
            state.lifted = target
            launch {
                scale.snapTo(SuggestDefaults.START_SCALE)
                scale.animateTo(1f, spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessMediumLow))
            }
            progress.animateTo(1f, tween(SuggestDefaults.IN_MS, easing = FastOutSlowInEasing))
        } else {
            launch { scale.animateTo(SuggestDefaults.START_SCALE, tween(SuggestDefaults.OUT_MS, easing = FastOutSlowInEasing)) }
            progress.animateTo(0f, tween(SuggestDefaults.OUT_MS, easing = FastOutSlowInEasing))
            state.lifted = null
        }
    }
    BackHandler(enabled = target != null) { state.queue.dismiss() }
    val visible = state.lifted ?: return
    val hole = { visible.bounds.translate(-state.origin) }
    Box(Modifier.fillMaxSize()) {
        Box(
            Modifier.fillMaxSize().drawBehind {
                drawRect(Color.Black, alpha = SuggestDefaults.SCRIM_ALPHA * progress.value)
                // The element over the dimming, where it is: as bright as ever, its glow too.
                val rect = hole()
                translate(rect.left, rect.top) { drawLayer(visible.layer) }
            },
        )
        // Only while it is the one on screen: fading away it is in nobody's way.
        if (target != null) {
            TouchBlock(
                hole = { hole().roundToIntRect() },
                blocksHole = target.suggest.touch == SuggestTouch.BLOCKED,
                onTouch = { state.queue.dismiss() },
            )
        }
        Bubble(
            suggest = visible.suggest,
            hole = { hole().roundToIntRect() },
            shown = { progress.value },
            scale = { scale.value },
            // Still while it comes and goes.
            nudges = target != null,
        )
    }
}

/**
 * Takes every touch beside the hole, and in it too if [blocksHole]: nothing under it is touched, and a touch
 * that ends closes the suggest ([onTouch]). The hole itself has nothing over it otherwise, so the element in
 * it is touched as ever.
 */
@Composable
private fun TouchBlock(hole: () -> IntRect, blocksHole: Boolean, onTouch: () -> Unit) {
    val touched by rememberUpdatedState(onTouch)
    Layout(
        modifier = Modifier.fillMaxSize(),
        content = {
            repeat(if (blocksHole) 1 else 4) {
                Box(
                    Modifier.pointerInput(Unit) {
                        awaitEachGesture {
                            awaitFirstDown(requireUnconsumed = false).consume()
                            do {
                                val event = awaitPointerEvent()
                                event.changes.forEach { it.consume() }
                            } while (event.changes.any { it.pressed })
                            touched()
                        }
                    },
                )
            }
        },
    ) { measurables, constraints ->
        val size = IntSize(constraints.maxWidth, constraints.maxHeight)
        val rects = if (blocksHole) listOf(IntRect(0, 0, size.width, size.height)) else SuggestPlacement.around(hole(), size)
        val placeables = measurables.mapIndexed { index, measurable ->
            measurable.measure(Constraints.fixed(rects[index].width, rects[index].height))
        }
        layout(size.width, size.height) {
            placeables.forEachIndexed { index, placeable -> placeable.place(rects[index].left, rects[index].top) }
        }
    }
}

/**
 * The bubble by the hole, with a tail to the middle of the element: it fades in and grows out of the tail's tip
 * with a bounce, bounces off the element without a rest to be noticed, and shrinks back into the tip. It takes
 * no touches itself: one on it closes the suggest like any beside the element.
 */
@Composable
private fun Bubble(suggest: SuggestState, hole: () -> IntRect, shown: () -> Float, scale: () -> Float, nudges: Boolean) {
    val density = LocalDensity.current
    val safe = WindowInsets.safeDrawing
    val layoutDirection = LocalLayoutDirection.current
    // Where the tail is, known once the bubble is placed.
    var isAbove by remember { mutableStateOf(false) }
    var tipX by remember { mutableFloatStateOf(0f) }
    val tail = with(density) { SuggestDefaults.Tail.toPx() }
    val corner = with(density) { SuggestDefaults.Corner.toPx() }
    val halfBase = with(density) { SuggestDefaults.TailHalfBase.toPx() }
    val shape = remember(isAbove, tipX, tail, halfBase, corner) { BubbleShape(tipX, isAbove, tail, halfBase, corner) }
    val nudge = if (nudges) nudge() else null
    val nudgeDistance = with(density) { SuggestDefaults.Nudge.toPx() }
    Layout(
        modifier = Modifier.fillMaxSize(),
        content = {
            Column(
                modifier = Modifier
                    .graphicsLayer {
                        alpha = shown()
                        scaleX = scale()
                        scaleY = scaleX
                        // Out of the tail's tip, and towards the element.
                        transformOrigin = TransformOrigin(if (size.width > 0f) tipX / size.width else 0.5f, if (isAbove) 1f else 0f)
                        translationY = (nudge?.value ?: 0f) * nudgeDistance * if (isAbove) 1f else -1f
                        shadowElevation = SuggestDefaults.Elevation.toPx() * shown()
                        this.shape = shape
                    }
                    .background(MaterialTheme.colorScheme.primaryContainer, shape)
                    // The tail's room is kept on both sides: the bubble is as tall over the element as under it.
                    .padding(horizontal = 16.dp, vertical = 14.dp + SuggestDefaults.Tail)
                    // Read out when it comes.
                    .semantics(mergeDescendants = true) { liveRegion = LiveRegionMode.Polite },
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Text(
                    text = suggest.title,
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                )
                Text(
                    text = suggest.text,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                )
            }
        },
    ) { measurables, constraints ->
        val margin = SuggestDefaults.Margin.roundToPx()
        val area = IntRect(
            left = safe.getLeft(density, layoutDirection) + margin,
            top = safe.getTop(density) + margin,
            right = constraints.maxWidth - safe.getRight(density, layoutDirection) - margin,
            bottom = constraints.maxHeight - safe.getBottom(density) - margin,
        )
        val maxWidth = minOf(SuggestDefaults.MaxWidth.roundToPx(), area.width).coerceAtLeast(0)
        val placeable = measurables.single().measure(Constraints(maxWidth = maxWidth, maxHeight = area.height.coerceAtLeast(0)))
        val target = hole()
        val bubble = SuggestPlacement.bubble(
            hole = target,
            size = IntSize(placeable.width, placeable.height),
            area = area,
            gap = SuggestDefaults.Gap.roundToPx(),
        )
        isAbove = bubble.isAbove
        tipX = SuggestPlacement.tailTip(
            center = target.center.x - bubble.offset.x,
            width = placeable.width,
            inset = (SuggestDefaults.Corner + SuggestDefaults.TailHalfBase).roundToPx(),
        ).toFloat()
        layout(constraints.maxWidth, constraints.maxHeight) { placeable.place(bubble.offset) }
    }
}

/**
 * 0 away from the element, 1 by it, there and back without a rest, as a ball bounces off the element: fastest
 * at the element, where it turns at once, and slowing to a stop at the far point.
 */
@Composable
private fun nudge(): State<Float> = rememberInfiniteTransition(label = "suggest nudge").animateFloat(
    initialValue = 0f,
    targetValue = 1f,
    // Towards the element it speeds up all the way; played back, it slows all the way out.
    animationSpec = infiniteRepeatable(
        animation = tween(SuggestDefaults.NUDGE_MS, easing = NudgeEasing),
        repeatMode = RepeatMode.Reverse,
    ),
    label = "suggest nudge",
)

/** From rest, ever faster: a fall. */
private val NudgeEasing = CubicBezierEasing(0.11f, 0f, 0.5f, 0f)

/**
 * A rounded box with a tail whose tip is [tipX] from the box's left, on its top edge, or on its bottom one when
 * the bubble [isAbove] its element; the box leaves the tail's room ([tail], its height) on both those sides.
 * The tail rises out of the box's edge in a curve, no corner where they meet, [halfBase] to each side, and its
 * tip is round.
 */
private class BubbleShape(
    private val tipX: Float,
    private val isAbove: Boolean,
    private val tail: Float,
    private val halfBase: Float,
    private val corner: Float,
) : Shape {
    override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density): Outline {
        val box = Path().apply { addRoundRect(RoundRect(0f, tail, size.width, size.height - tail, CornerRadius(corner))) }
        val edge = if (isAbove) size.height - tail else tail
        val tip = if (isAbove) size.height else 0f
        // A hair inside the box, so the two make one outline.
        val inside = if (isAbove) edge - 1f else edge + 1f
        val pointer = Path().apply {
            moveTo(tipX - halfBase, inside)
            lineTo(tipX - halfBase, edge)
            // Along the edge at first, then up to the tip, where it turns over.
            cubicTo(tipX - halfBase * 0.45f, edge, tipX - halfBase * 0.22f, tip, tipX, tip)
            cubicTo(tipX + halfBase * 0.22f, tip, tipX + halfBase * 0.45f, edge, tipX + halfBase, edge)
            lineTo(tipX + halfBase, inside)
            close()
        }
        return Outline.Generic(Path.combine(PathOperation.Union, box, pointer))
    }
}

private object SuggestDefaults {
    const val IN_MS = 260
    const val OUT_MS = 200

    /** As dark as the system makes what is behind a dialog. */
    const val SCRIM_ALPHA = 0.6f

    /** The bubble grows from this size as it fades in. */
    const val START_SCALE = 0.6f

    val Corner = 20.dp
    val Elevation = 6.dp
    val MaxWidth = 300.dp

    /** The tail's height. */
    val Tail = 9.dp

    /** Half the tail's width where it leaves the box, its curve into the edge included. */
    val TailHalfBase = 16.dp

    /** How far the bubble nudges towards its element, and how long one way takes. */
    val Nudge = 6.dp
    const val NUDGE_MS = 520

    /** Between the bubble and the screen's edges and bars. */
    val Margin = 16.dp

    /** Between the tail's tip and the element at the far point of a nudge; more than a nudge. */
    val Gap = 10.dp
}
