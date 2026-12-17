package app.ciel.haze.ui.icons

import android.os.Build
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.size
import androidx.compose.material3.LocalContentColor
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.takeOrElse
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.min
import com.composables.sfsymbols.SfEffectScope
import com.composables.sfsymbols.SfSymbol
import com.composables.sfsymbols.SfSymbolEffect
import com.composables.sfsymbols.SfSymbolIcon
import com.composables.sfsymbols.SfWeight
import java.util.concurrent.ConcurrentHashMap

/**
 * Apple's own symbol behind each drawn icon, so it can bounce by Apple's real
 * layers ([SymbolMotion.layered]). Android 12+ only; below that, and for any icon
 * with no symbol here, the drawn bounce stays.
 */
internal object LayeredSymbols {
    /** Glyphs drawn by hand rather than taken from the library: the tabs and the player's. */
    private val drawn: Map<ImageVector, String> by lazy {
        mapOf(
            CielIcons.Home to "music.note.house.fill",
            CielIcons.TabExplore to "square.grid.2x2.fill",
            CielIcons.TabRadio to "dot.radiowaves.left.and.right",
            CielIcons.TabLibrary to "music.note.square.stack.fill",
            CielIcons.TabSearch to "magnifyingglass",
            CielIcons.LyricsQuote to "quote.bubble",
            CielIcons.AirPlay to "airplayaudio",
            CielIcons.Queue to "list.bullet",
            CielIcons.Shuffle to "shuffle",
            CielIcons.Repeat to "repeat",
            CielIcons.QueueRepeat to "repeat",
            CielIcons.QueueRepeatOne to "repeat.1",
            CielIcons.Infinity to "infinity",
            CielIcons.Star to "star",
            CielIcons.StarFilled to "star.fill",
            CielIcons.Plus to "plus",
        )
    }

    /** "gearshape.2.fill" → "gearshape2fill": what the library's vector names reduce to as well. */
    private val byKey: Map<String, SfSymbol> by lazy { SfSymbol.all.associateBy { key(it.name) } }
    private val found = ConcurrentHashMap<ImageVector, Any>()
    private val NONE = Any()
    private val bounce = SfSymbolEffect.Bounce(scope = SfEffectScope.ByLayer)

    private fun key(name: String) = name.replace(".", "").lowercase()

    private fun symbolFor(icon: ImageVector): SfSymbol? = found.getOrPut(icon) {
        drawn[icon]?.let { SfSymbol.named(it) }
            ?: icon.name.takeIf { it.startsWith(LIBRARY_PREFIX) }
                ?.let { byKey[key(it.removePrefix(LIBRARY_PREFIX).removeSuffix(".bold"))] }
            ?: NONE
    } as? SfSymbol

    fun install() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return
        // Built off the main thread: indexing ~9,000 names should not hold up a first frame.
        Thread({ runCatching { byKey } }, "sf-symbol-index").start()
        SymbolMotion.layered = layered@{ icon, description, modifier, tint, bounces ->
            val symbol = remember(icon) { runCatching { symbolFor(icon) }.getOrNull() } ?: return@layered false
            val color = tint.takeOrElse { LocalContentColor.current }
            // The icon's own size, as the drawn icon takes it, with the symbol drawn
            // smaller inside so a bounce has room to grow without being cut off.
            BoxWithConstraints(modifier.size(icon.defaultWidth, icon.defaultHeight), contentAlignment = Alignment.Center) {
                SfSymbolIcon(
                    symbol = symbol,
                    size = min(maxWidth, maxHeight) * BOUNCE_ROOM,
                    weight = SfWeight.Semibold,
                    tint = color,
                    effect = bounce,
                    trigger = bounces,
                    contentDescription = description,
                )
            }
            true
        }
    }

    /** The symbol's share of its box; the rest is headroom for the bounce. */
    private const val BOUNCE_ROOM = 0.8f
    private const val LIBRARY_PREFIX = "Monochrome.SF"
}
