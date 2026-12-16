package app.ciel.haze.ui.components

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.updateTransition
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.ContentDrawScope
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.isTraversalGroup
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.util.lerp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.ciel.haze.R
import app.ciel.haze.data.settings.AppSettings
import app.ciel.haze.data.settings.GlassMaterial
import app.ciel.haze.ui.components.backdrop.backdrops.layerBackdrop
import app.ciel.haze.ui.components.backdrop.backdrops.rememberLayerBackdrop
import kotlinx.coroutines.flow.first

/** Expands from the dock's Search control while the presenting tab stays mounted. */
@Composable
internal fun SearchPopup(
    visible: Boolean,
    autoFocus: Boolean,
    query: String,
    onQueryChange: (String) -> Unit,
    onSubmit: () -> Unit,
    onClose: () -> Unit,
    placeholder: String,
    content: @Composable (contentPadding: PaddingValues, toolbarBottom: Dp) -> Unit,
) {
    val reducedMotion by AppSettings.reduceAnimation.collectAsStateWithLifecycle()
    val transition = updateTransition(visible, label = "Search popup")
    val reveal by transition.animateFloat(transitionSpec = {
        tween(if (reducedMotion) 0 else if (targetState) 300 else 210)
    }, label = "Search reveal") { if (it) 1f else 0f }
    if (!transition.currentState && !transition.targetState) return

    val top = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val bottom = WindowInsets.navigationBars.union(WindowInsets.ime).asPaddingValues().calculateBottomPadding()
    val dockInset = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    val title = stringResource(R.string.search)
    val focusRequester = remember { FocusRequester() }
    val focus = LocalFocusManager.current
    val keyboard = LocalSoftwareKeyboardController.current
    val dismiss = {
        focus.clearFocus(force = true)
        keyboard?.hide()
        onClose()
    }
    BackHandler(enabled = visible, onBack = dismiss)
    LaunchedEffect(visible, autoFocus) {
        if (visible && autoFocus) {
            snapshotFlow { reveal }.first { it >= 0.95f }
            focusRequester.requestFocus()
            keyboard?.show()
        } else if (!visible) {
            focus.clearFocus(force = true)
            keyboard?.hide()
        }
    }

    val background = MaterialTheme.colorScheme.background
    val paintScene: ContentDrawScope.() -> Unit = remember(background) {
        { drawRect(background); drawContent() }
    }
    val backdrop = rememberLayerBackdrop(onDraw = paintScene)
    val glass = LocalLiquidGlassEnabled.current && isGlassSupported() && !rememberGlassSpec(GlassMaterial.FloatingControl).opaque
    val toolbarHeight = 48.dp

    Box(
        Modifier
            .fillMaxSize()
            .semantics { paneTitle = title; isTraversalGroup = true }
            .pointerInput(Unit) { detectTapGestures(onTap = {}) }
            .drawWithCache {
                val path = Path()
                onDrawWithContent {
                    val fraction = reveal
                    if (fraction >= 1f) {
                        drawContent()
                    } else {
                        val radius = 24.dp.toPx()
                        val centerX = size.width * 0.86f
                        val centerY = size.height - dockInset.toPx() - 44.dp.toPx()
                        val area = Rect(
                            lerp(centerX - radius, 0f, fraction),
                            lerp(centerY - radius, 0f, fraction),
                            lerp(centerX + radius, size.width, fraction),
                            lerp(centerY + radius, size.height, fraction),
                        )
                        path.reset()
                        path.addRoundRect(RoundRect(area, CornerRadius(lerp(radius, 0f, fraction))))
                        clipPath(path) { this@onDrawWithContent.drawContent() }
                    }
                }
            }
            .background(background),
    ) {
        Box(Modifier.fillMaxSize().then(if (glass) Modifier.layerBackdrop(backdrop) else Modifier)) {
            content(PaddingValues(bottom = bottom + 16.dp), top + toolbarHeight + 18.dp)
        }
        Row(
            modifier = Modifier.fillMaxWidth().padding(start = 16.dp, end = 12.dp, top = top + 6.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            val field = Modifier.weight(1f).height(toolbarHeight)
            val surface = if (glass) {
                field.liquidGlass(CircleShape, material = GlassMaterial.FloatingControl, backdropOverride = backdrop)
            } else {
                field.clip(CircleShape).background(MaterialTheme.colorScheme.surfaceVariant)
            }
            CompositionLocalProvider(LocalSearchFieldOnSurface provides true) {
                SearchField(query, onQueryChange, onSubmit, focusRequester, placeholder, surface)
            }
            TextButton(onClick = dismiss, modifier = Modifier.height(toolbarHeight)) {
                Text(stringResource(R.string.cancel))
            }
        }
    }
}
