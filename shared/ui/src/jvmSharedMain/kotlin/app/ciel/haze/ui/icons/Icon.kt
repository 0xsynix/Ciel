package app.ciel.haze.ui.icons

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.material3.LocalContentColor
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.graphics.vector.Group
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.Path
import androidx.compose.ui.graphics.vector.VectorComposable
import androidx.compose.ui.graphics.vector.VectorGroup
import androidx.compose.ui.graphics.vector.VectorNode
import androidx.compose.ui.graphics.vector.VectorPath
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onVisibilityChanged
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.offset
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.MotionDurationScale
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.sin
import androidx.compose.material3.Icon as MaterialIcon

/**
 * Where SF Symbols are installed (Android and TV), an icon bounces layer by
 * layer, as Apple's `.bounce.byLayer` does, each time it comes on screen, is tapped, its
 * symbol changes or its bounceKey does. Desktop keeps Material icons and draws
 * them still.
 */
object SymbolMotion {
    @Volatile var enabled: Boolean = false

    /** Transport controls, chevrons and ellipses are tapped too often to animate. */
    @Volatile var still: Set<ImageVector> = emptySet()

    /**
     * Draws an icon from Apple's own symbol layers and bounces them each time
     * `bounces` grows; false when it has no symbol for the icon, which then keeps
     * the drawn bounce below. Installed on Android 12+ only.
     */
    @Volatile var layered: (@Composable (icon: ImageVector, description: String?, modifier: Modifier, tint: Color, bounces: Int) -> Boolean)? = null
}

@Composable
fun Icon(
    imageVector: ImageVector,
    contentDescription: String?,
    modifier: Modifier = Modifier,
    tint: Color = LocalContentColor.current,
    /** Bounces again whenever this changes, as a tab does when it is picked. */
    bounceKey: Any? = null,
) {
    if (!SymbolMotion.enabled || imageVector in SymbolMotion.still) {
        MaterialIcon(imageVector, contentDescription, modifier, tint)
        return
    }
    // Like the mood cards: only the system's "remove animations" stops it, not the app's Reduce animation.
    val systemScale = rememberCoroutineScope().coroutineContext[MotionDurationScale]?.scaleFactor
    val reduceMotion by rememberUpdatedState(systemScale == 0f)
    val bounces = remember { mutableIntStateOf(0) }
    // Coming on screen is handled below; this is a change of symbol or bounceKey while shown.
    val first = remember { booleanArrayOf(true) }
    LaunchedEffect(imageVector, bounceKey) {
        if (first[0]) first[0] = false else if (!reduceMotion) bounces.intValue++
    }
    // Every time it comes into view, scrolling included: lists build rows before
    // they are on screen, so a bounce on first composition would play unseen.
    val tapping = modifier.onVisibilityChanged(minFractionVisible = 0.5f) { visible ->
        if (visible && !reduceMotion) bounces.intValue++
    }.pointerInput(Unit) {
        awaitEachGesture {
            awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
            if (waitForUpOrCancellation(PointerEventPass.Initial) != null && !reduceMotion) bounces.intValue++
        }
    }
    val layered = SymbolMotion.layered
    if (layered != null && layered(imageVector, contentDescription, tapping, tint, bounces.intValue)) return

    val progress = remember { Animatable(0f) }
    val layers = remember(imageVector) { layerCount(imageVector.root) }
    LaunchedEffect(bounces.intValue) {
        if (bounces.intValue == 0) return@LaunchedEffect
        progress.snapTo(0f)
        progress.animateTo(1f, tween(bounceMillis(layers), easing = LinearEasing))
        progress.snapTo(0f)
    }
    val painter = rememberVectorPainter(
        defaultWidth = imageVector.defaultWidth,
        defaultHeight = imageVector.defaultHeight,
        viewportWidth = imageVector.viewportWidth,
        viewportHeight = imageVector.viewportHeight,
        name = imageVector.name,
        tintBlendMode = imageVector.tintBlendMode,
        autoMirror = imageVector.autoMirror,
    ) { w, h ->
        Bouncing(imageVector.root, progress.value, w / 2f, h, layerParent = true)
    }
    MaterialIcon(painter, contentDescription, tapping, tint)
}

/**
 * Gives what follows [room] more space on every side without moving anything
 * else: a blend or offscreen layer applied after it is that much larger, so a
 * bouncing icon inside isn't cut off at its own edges. Follow the layer with
 * `.padding(room)` so the icon keeps its size.
 */
fun Modifier.bounceRoom(room: Dp = BOUNCE_ROOM): Modifier = layout { measurable, constraints ->
    val r = room.roundToPx()
    val placeable = measurable.measure(constraints.offset(2 * r, 2 * r))
    layout((placeable.width - 2 * r).coerceAtLeast(0), (placeable.height - 2 * r).coerceAtLeast(0)) {
        placeable.place(-r, -r)
    }
}

val BOUNCE_ROOM = 8.dp

@Composable
fun Icon(painter: Painter, contentDescription: String?, modifier: Modifier = Modifier, tint: Color = LocalContentColor.current) =
    MaterialIcon(painter, contentDescription, modifier, tint)

@Composable
fun Icon(bitmap: ImageBitmap, contentDescription: String?, modifier: Modifier = Modifier, tint: Color = LocalContentColor.current) =
    MaterialIcon(bitmap, contentDescription, modifier, tint)

private const val LAYER_MILLIS = 420
private const val LAYER_STAGGER = 90

internal fun bounceMillis(layers: Int) = LAYER_MILLIS + LAYER_STAGGER * (layers - 1).coerceAtLeast(0)

/** The layers are the children of the first group that has more than one. */
internal fun layerCount(group: VectorGroup): Int {
    var g = group
    while (g.size == 1 && g[0] is VectorGroup) g = g[0] as VectorGroup
    return g.size.coerceAtLeast(1)
}

/**
 * Layer [index]'s scale at [progress] through the whole effect: a quick swell
 * that settles back, each layer starting [LAYER_STAGGER] ms after the one before.
 */
internal fun layerScale(index: Int, layers: Int, progress: Float): Float {
    if (progress <= 0f || progress >= 1f) return 1f
    val total = bounceMillis(layers).toFloat()
    val t = ((progress * total - index * LAYER_STAGGER) / LAYER_MILLIS).coerceIn(0f, 1f)
    if (t == 0f || t == 1f) return 1f
    return 1f + 0.2f * sin(PI * 1.5 * t).toFloat() * exp(-2.5f * t)
}

/**
 * Draws [group] as it is, wrapping each layer in a scale about the symbol's
 * foot, the way a bounce pushes up from its baseline.
 */
@Composable
@VectorComposable
private fun Bouncing(group: VectorGroup, progress: Float, pivotX: Float, pivotY: Float, layerParent: Boolean) {
    val layerLevel = layerParent && !(group.size == 1 && group[0] is VectorGroup)
    val layers = group.size
    for (i in 0 until group.size) {
        val node = group[i]
        if (layerLevel) {
            val s = layerScale(i, layers, progress)
            Group(scaleX = s, scaleY = s, pivotX = pivotX, pivotY = pivotY) {
                Node(node, progress, pivotX, pivotY, layerParent = false)
            }
        } else {
            Node(node, progress, pivotX, pivotY, layerParent)
        }
    }
}

@Composable
@VectorComposable
private fun Node(node: VectorNode, progress: Float, pivotX: Float, pivotY: Float, layerParent: Boolean) {
    when (node) {
        is VectorGroup -> Group(
            name = node.name,
            rotation = node.rotation,
            pivotX = node.pivotX,
            pivotY = node.pivotY,
            scaleX = node.scaleX,
            scaleY = node.scaleY,
            translationX = node.translationX,
            translationY = node.translationY,
            clipPathData = node.clipPathData,
        ) {
            // The pivot is in the viewport's space; undo this group's own move and scale.
            val px = (pivotX - node.translationX - node.pivotX) / node.scaleX + node.pivotX
            val py = (pivotY - node.translationY - node.pivotY) / node.scaleY + node.pivotY
            Bouncing(node, progress, px, py, layerParent)
        }
        is VectorPath -> Path(
            pathData = node.pathData,
            pathFillType = node.pathFillType,
            name = node.name,
            fill = node.fill,
            fillAlpha = node.fillAlpha,
            stroke = node.stroke,
            strokeAlpha = node.strokeAlpha,
            strokeLineWidth = node.strokeLineWidth,
            strokeLineCap = node.strokeLineCap,
            strokeLineJoin = node.strokeLineJoin,
            strokeLineMiter = node.strokeLineMiter,
            trimPathStart = node.trimPathStart,
            trimPathEnd = node.trimPathEnd,
            trimPathOffset = node.trimPathOffset,
        )
    }
}
