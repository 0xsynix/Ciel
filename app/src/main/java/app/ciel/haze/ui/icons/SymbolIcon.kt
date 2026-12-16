/*
 * Adapted from Ciel-source (2).zip, Ciel/app/src/main/kotlin/app/ciel/haze/ui/component/SymbolIcon.kt.
 * Copyright (C) 2026 Convx Project. Licensed under GPL-3.0, see the repository LICENSE.
 */
package app.ciel.haze.ui.icons

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.interaction.InteractionSource
import androidx.compose.foundation.interaction.PressInteraction
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.ciel.haze.ui.components.rememberReducedMotion
import com.composables.sfsymbols.SfEffectScope
import com.composables.sfsymbols.SfRenderingMode
import com.composables.sfsymbols.SfSymbol
import com.composables.sfsymbols.SfSymbolEffect
import com.composables.sfsymbols.SfSymbolIcon
import com.composables.sfsymbols.SfSymbolTransition
import com.composables.sfsymbols.SfWeight
import java.util.Collections
import java.util.concurrent.ConcurrentHashMap

/** Default glyph size for symbols which do not set a size explicitly. */
val LocalSymbolIconSize = compositionLocalOf { 24.dp }

private val defaultBounce = SfSymbolEffect.Bounce(scope = SfEffectScope.ByLayer)
private val symbolsShownOnEnter = Collections.synchronizedSet(HashSet<Any>())
private val symbolCache = ConcurrentHashMap<String, SfSymbol>()
private val stillSymbols = setOf(
    "play", "play.fill", "pause", "pause.fill", "forward", "forward.fill",
    "backward", "backward.fill", "forward.end", "forward.end.fill",
    "backward.end", "backward.end.fill", "gobackward", "goforward",
)

/**
 * Shared Compose SF Symbol with explicit animation triggers. Transport controls,
 * chevrons and ellipses stay still, and so does everything under reduced motion
 * (the app setting or the system one, unless the caller overrides it).
 */
@Composable
fun SymbolIcon(
    symbol: SfSymbol,
    contentDescription: String?,
    modifier: Modifier = Modifier,
    size: Dp = LocalSymbolIconSize.current,
    tint: Color = Color.Unspecified,
    weight: SfWeight = SfWeight.Bold,
    mode: SfRenderingMode = SfRenderingMode.Hierarchical,
    bounceOnEnter: Boolean = false,
    enterKey: Any? = null,
    bounceOnChange: Boolean = false,
    bounceOnTouch: Boolean = false,
    selected: Boolean? = null,
    replayOn: Any? = null,
    variableValue: Float? = null,
    reducedMotion: Boolean = rememberReducedMotion(),
    interactionSource: InteractionSource? = null,
) {
    val name = symbol.name
    val still = isStillSymbol(name)
    val hasTrigger = bounceOnEnter || bounceOnChange || bounceOnTouch ||
        selected != null || replayOn != null || interactionSource != null
    val effect = defaultBounce.takeIf { !still && !reducedMotion && hasTrigger }
    var trigger by remember { mutableIntStateOf(0) }

    if (bounceOnEnter && !still) {
        LaunchedEffect(enterKey) {
            if (enterKey == null || symbolsShownOnEnter.add(enterKey)) trigger++
        }
    }

    var initialName by remember { mutableStateOf(name) }
    LaunchedEffect(name) {
        if (initialName != name) {
            if (bounceOnChange) trigger++
            initialName = name
        }
    }

    if (selected != null) {
        var wasSelected by remember { mutableStateOf(selected) }
        LaunchedEffect(selected) {
            if (selected && !wasSelected) trigger++
            wasSelected = selected
        }
    }

    if (replayOn != null) {
        var lastReplay by remember { mutableStateOf(replayOn) }
        LaunchedEffect(replayOn) {
            if (lastReplay != replayOn) trigger++
            lastReplay = replayOn
        }
    }

    val shownValue by animateFloatAsState(variableValue ?: 1f, label = "symbolValue")
    if (interactionSource != null) {
        LaunchedEffect(interactionSource, reducedMotion) {
            interactionSource.interactions.collect { interaction ->
                if (!reducedMotion && interaction is PressInteraction.Press) trigger++
            }
        }
    }

    var iconModifier = modifier
    if (bounceOnTouch && interactionSource == null && effect != null) {
        iconModifier = iconModifier.pointerInput(name, reducedMotion) {
            awaitEachGesture {
                awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                if (waitForUpOrCancellation(PointerEventPass.Initial) != null) trigger++
            }
        }
    }

    SfSymbolIcon(
        symbol = symbol,
        modifier = iconModifier,
        size = size,
        weight = weight,
        mode = mode,
        tint = tint,
        variableValue = if (variableValue != null) shownValue else null,
        effect = effect,
        trigger = trigger,
        transition = SfSymbolTransition.MagicReplace,
        contentDescription = contentDescription,
    )
}

/** Resolve and cache a named SF Symbol, such as `heart.fill` or `waveform`. */
fun sfSymbol(name: String): SfSymbol = symbolCache.getOrPut(name) {
    SfSymbol.named(name) ?: error("Unknown SF Symbol: $name")
}

/** Transport controls, chevrons and ellipses never bounce: they are tapped too often to animate. */
internal fun isStillSymbol(name: String): Boolean =
    name in stillSymbols || name.startsWith("chevron.") || name == "ellipsis" || name.startsWith("ellipsis.")
