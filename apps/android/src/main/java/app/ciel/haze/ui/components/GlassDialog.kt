package app.ciel.haze.ui.components

import android.os.Build
import android.view.View
import android.view.WindowManager
import androidx.compose.foundation.border
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.shape.CornerBasedShape
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.ProvideTextStyle
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.window.Dialog
import androidx.compose.foundation.layout.ColumnScope
import kotlinx.coroutines.launch
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.ciel.haze.data.settings.AppSettings
import app.ciel.haze.data.settings.GlassMaterial
import app.ciel.haze.ui.components.backdrop.backdrops.LayerBackdrop

private val SHEET_SHAPE = RoundedCornerShape(34.dp)
internal val ModalSheetTopShape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)

internal class SheetBackdropHost(val layer: LayerBackdrop) {
    private var sheets by mutableIntStateOf(0)
    val active: Boolean get() = sheets > 0

    fun attach() { sheets++ }
    fun detach() { sheets-- }
}

internal val LocalSheetBackdrop = staticCompositionLocalOf<SheetBackdropHost?> { null }

/** Surface tint for detached TV dialogs, which have no Activity backdrop host. */
@Composable
fun glassPopupColor(): Color {
    val spec = rememberGlassSpec(GlassMaterial.Modal)
    val enabled by AppSettings.liquidGlass.collectAsStateWithLifecycle()
    val crossWindowBlur = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
        LocalView.current.context.getSystemService(WindowManager::class.java)?.isCrossWindowBlurEnabled == true
    val base = if (MaterialTheme.colorScheme.surface.luminance() > 0.5f) Color(0xFFFAFAFA) else Color(0xFF1C1C1E)
    return if (enabled && !spec.opaque && crossWindowBlur) base.copy(alpha = spec.surfaceOpacity) else base
}

/** Uses Android window blur for detached TV dialogs. */
@Composable
fun GlassWindowBlur() {
    val view = LocalView.current
    val spec = rememberGlassSpec(GlassMaterial.Modal)
    val enabled by AppSettings.liquidGlass.collectAsStateWithLifecycle()
    val radius = with(LocalDensity.current) { spec.blurDp.dp.roundToPx() }
    DisposableEffect(view, enabled, spec.opaque, radius) {
        val window = view.dialogWindow()
        if (window != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            if (enabled && !spec.opaque && radius > 0) {
                window.addFlags(WindowManager.LayoutParams.FLAG_BLUR_BEHIND)
                window.attributes = window.attributes.apply { blurBehindRadius = radius }
            } else {
                window.clearFlags(WindowManager.LayoutParams.FLAG_BLUR_BEHIND)
            }
        }
        onDispose {}
    }
}

/** The sheet samples the live scene from the Activity, including its player and controls. */
@Composable
internal fun Modifier.sheetGlass(shape: Shape): Modifier {
    val host = LocalSheetBackdrop.current
    val rounded = shape as? CornerBasedShape
    val spec = rememberGlassSpec(GlassMaterial.Sheet)
    if (host != null && rounded != null && LocalLiquidGlassEnabled.current && isGlassSupported() && !spec.opaque) {
        return liquidGlass(rounded, material = GlassMaterial.Sheet, backdropOverride = host.layer)
    }
    return clip(shape).background(MaterialTheme.colorScheme.surface, shape).border(GLASS_EDGE_WIDTH, GLASS_EDGE_COLOR, shape)
}

private fun View.dialogWindow(): android.view.Window? {
    var v: Any? = this
    while (v != null) {
        if (v is DialogWindowProvider) return v.window
        v = (v as? View)?.parent
    }
    return null
}

/**
 * Every popup's presentation: it rises from the bottom on a spring and floats
 * on the popup glass, clear of the screen edges. Tapping outside, Back or a
 * downward swipe sends it back down before [onDismissRequest]. [fullHeight]
 * makes it a page-sized sheet, for something to work in rather than answer.
 * [content] gets a dismiss that plays the same exit.
 */
@Composable
fun GlassSheet(
    onDismissRequest: () -> Unit,
    modifier: Modifier = Modifier,
    shape: Shape = SHEET_SHAPE,
    properties: DialogProperties = DialogProperties(),
    fullHeight: Boolean = false,
    contentPadding: androidx.compose.foundation.layout.PaddingValues =
        androidx.compose.foundation.layout.PaddingValues(start = 24.dp, end = 24.dp, bottom = 18.dp),
    content: @Composable ColumnScope.(dismiss: () -> Unit) -> Unit,
) {
    val host = LocalSheetBackdrop.current
    DisposableEffect(host) {
        host?.attach()
        onDispose { host?.detach() }
    }
    val scope = rememberCoroutineScope()
    val offset = remember { Animatable(1f) } // 1 = fully below the screen, 0 = in place
    var heightPx by remember { mutableFloatStateOf(0f) }
    LaunchedEffect(Unit) { offset.animateTo(0f, spring(dampingRatio = 0.82f, stiffness = 380f)) }
    val dismiss: () -> Unit = {
        scope.launch {
            offset.animateTo(1f, tween(220))
            onDismissRequest()
        }
    }
    Dialog(
        onDismissRequest = { if (properties.dismissOnBackPress) dismiss() },
        properties = DialogProperties(
            dismissOnBackPress = properties.dismissOnBackPress,
            dismissOnClickOutside = false,
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false,
            securePolicy = properties.securePolicy,
        ),
    ) {
        val view = LocalView.current
        DisposableEffect(view) {
            view.dialogWindow()?.setDimAmount(0.28f)
            onDispose {}
        }
        Box(
            Modifier
                .fillMaxSize()
                .pointerInput(Unit) { detectTapGestures { if (properties.dismissOnClickOutside) dismiss() } },
            contentAlignment = Alignment.BottomCenter,
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = modifier
                    .windowInsetsPadding(WindowInsets.navigationBars.union(WindowInsets.ime))
                    .then(if (fullHeight) Modifier.windowInsetsPadding(WindowInsets.statusBars).padding(top = 8.dp) else Modifier)
                    .padding(horizontal = 10.dp, vertical = 10.dp)
                    .widthIn(max = 560.dp)
                    .fillMaxWidth()
                    .then(if (fullHeight) Modifier.fillMaxSize() else Modifier)
                    .onSizeChanged { heightPx = it.height.toFloat() }
                    .graphicsLayer { translationY = offset.value * (heightPx + 80f * density) }
                    .sheetGlass(shape)
                    .pointerInput(Unit) { detectTapGestures { } }, // taps on the sheet stay on it
            ) {
                // The grabber row is the drag handle, so lists inside keep their own scrolling.
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(30.dp)
                        .draggable(
                            orientation = Orientation.Vertical,
                            state = rememberDraggableState { dy ->
                                if (heightPx > 0f) scope.launch { offset.snapTo((offset.value + dy / heightPx).coerceIn(0f, 1f)) }
                            },
                            onDragStopped = { velocity ->
                                if (offset.value > 0.3f || velocity > 1500f) dismiss()
                                else offset.animateTo(0f, spring(dampingRatio = 0.82f, stiffness = 380f))
                            },
                        ),
                ) {
                    Box(
                        Modifier
                            .size(width = 36.dp, height = 5.dp)
                            .background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.22f), CircleShape),
                    )
                }
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier.fillMaxWidth().weight(1f, fill = fullHeight).padding(contentPadding),
                ) { content(dismiss) }
            }
        }
    }
}

/** A centered alert with separate, hairline-divided actions. */
@Composable
fun GlassAlertDialog(
    onDismissRequest: () -> Unit,
    confirmButton: @Composable () -> Unit,
    modifier: Modifier = Modifier,
    dismissButton: (@Composable () -> Unit)? = null,
    icon: (@Composable () -> Unit)? = null,
    title: (@Composable () -> Unit)? = null,
    text: (@Composable () -> Unit)? = null,
    shape: Shape = RoundedCornerShape(22.dp),
    containerColor: Color = Color.Unspecified,
    properties: DialogProperties = DialogProperties(),
) {
    Dialog(onDismissRequest = onDismissRequest, properties = properties) {
        GlassWindowBlur()
        val divider = MaterialTheme.colorScheme.outlineVariant
        Column(
            modifier = modifier.widthIn(max = 340.dp).fillMaxWidth()
                .clip(shape).background(if (containerColor == Color.Unspecified) glassPopupColor() else containerColor)
                .border(GLASS_EDGE_WIDTH, GLASS_EDGE_COLOR, shape),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Column(
                Modifier.fillMaxWidth().padding(horizontal = 22.dp, vertical = 20.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                if (icon != null) {
                    CompositionLocalProvider(LocalContentColor provides MaterialTheme.colorScheme.secondary) { icon() }
                    Spacer(Modifier.height(10.dp))
                }
                if (title != null) {
                    ProvideTextStyle(MaterialTheme.typography.titleLarge.copy(textAlign = TextAlign.Center)) {
                        CompositionLocalProvider(LocalContentColor provides MaterialTheme.colorScheme.onSurface) { title() }
                    }
                }
                if (text != null) {
                    if (title != null) Spacer(Modifier.height(8.dp))
                    ProvideTextStyle(MaterialTheme.typography.bodyMedium.copy(textAlign = TextAlign.Center)) {
                        CompositionLocalProvider(LocalContentColor provides MaterialTheme.colorScheme.onSurfaceVariant) { text() }
                    }
                }
            }
            Spacer(Modifier.fillMaxWidth().height(0.5.dp).background(divider))
            Row(Modifier.fillMaxWidth().heightIn(min = 48.dp), verticalAlignment = Alignment.CenterVertically) {
                if (dismissButton != null) {
                    Box(Modifier.weight(1f), contentAlignment = Alignment.Center) { dismissButton() }
                    Spacer(Modifier.width(0.5.dp).height(48.dp).background(divider))
                }
                Box(Modifier.weight(1f), contentAlignment = Alignment.Center) { confirmButton() }
            }
        }
    }
}
