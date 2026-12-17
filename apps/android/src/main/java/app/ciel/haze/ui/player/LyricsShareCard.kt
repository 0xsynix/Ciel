package app.ciel.haze.ui.player

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.BlurMaskFilter
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.RectF
import android.graphics.Shader
import app.ciel.haze.data.lyrics.CharGrowth
import app.ciel.haze.data.lyrics.GrowingWord
import app.ciel.haze.data.lyrics.LyricLine
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.core.content.res.ResourcesCompat
import app.ciel.haze.R
import app.ciel.haze.ui.replay.Fonts
import app.ciel.haze.ui.replay.drawArtwork
import app.ciel.haze.ui.replay.drawLogo
import app.ciel.haze.ui.replay.ellipsised
import app.ciel.haze.ui.replay.loadBitmap
import kotlin.math.roundToInt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

internal suspend fun lyricsCardPainter(
    context: Context,
    card: LyricsShareRequest,
    story: Boolean = false,
    showLogo: Boolean = true,
    transparent: Boolean = false,
): LyricsCardPainter = withContext(Dispatchers.Default) {
    val type = Fonts(context)
    val cover = card.artworkUrl?.let { loadBitmap(context, it) }
    val layout = if (story) {
        layoutStory(context, type, card, cover, showLogo, transparent)
    } else {
        layoutCard(context, type, card, cover, showLogo, transparent)
    }
    LyricsCardPainter(layout, card.lines)
}

internal class PlacedRow internal constructor(val row: Row, val x: Float, val baseline: Float)

internal class CardLayout internal constructor(val width: Int, val height: Int, val base: Bitmap, val rows: List<PlacedRow>)

private fun place(plan: Plan, x: Float, top: Float): List<PlacedRow> {
    var y = top
    return plan.rows.map { row ->
        val baseline = y + row.gapBefore - row.paint.ascent() +
            if (row.isGap) row.paint.textSize * GAP_MARKER_OFFSET else 0f
        y += row.gapBefore + row.height
        val rowW = row.paint.measureText(row.text)
        val rowX = if (row.rtl) x + plan.width - rowW else x
        PlacedRow(row, rowX, baseline)
    }
}

private fun layoutCard(
    context: Context,
    type: Fonts,
    card: LyricsShareRequest,
    cover: Bitmap?,
    showLogo: Boolean,
    transparent: Boolean,
): CardLayout {
    val headTop = if (showLogo) HEADER_BOTTOM + GAP_ABOVE_BODY else FOOTER_PAD
    val frameRoom = MAX_CARD_H - FOOTER_THUMB - FOOTER_PAD - GAP_BELOW_BODY - headTop
    val plan = fittestPlan(type, card.lines, frameRoom)
    val bodyTop = headTop
    val bodyBottom = bodyTop + plan.content
    val cardH = bodyBottom + GAP_BELOW_BODY + FOOTER_THUMB + FOOTER_PAD

    val bitmap = Bitmap.createBitmap(CARD_W, cardH.roundToInt(), Bitmap.Config.ARGB_8888)
    val canvas = Canvas(bitmap)
    if (!transparent) drawPlayerBackdrop(canvas, card.backdrop, cardH)

    if (showLogo) {
        val brand = type.heading(46f, 0xE6FFFFFF.toInt()).apply {
            textAlign = Paint.Align.RIGHT
        }
        canvas.drawText(BRAND, CARD_W - CARD_MARGIN, HEADER_BASELINE, brand)
        drawLogo(
            canvas,
            context,
            CARD_W - CARD_MARGIN - brand.measureText(BRAND) - LOGO_GAP,
            HEADER_BASELINE,
        )
    }

    val thumbY = cardH - FOOTER_PAD - FOOTER_THUMB
    drawArtwork(canvas, cover, card.song.title, CARD_MARGIN, thumbY, FOOTER_THUMB, false)
    val textX = CARD_MARGIN + FOOTER_THUMB + 34f
    val room = CARD_W - CARD_MARGIN - textX
    val title = type.body(50f, Color.WHITE, bold = true)
    canvas.drawText(ellipsised(card.song.title, title, room), textX, thumbY + 74f, title)
    val artist = type.body(42f, 0x99FFFFFF.toInt())
    canvas.drawText(ellipsised(card.song.artist, artist, room), textX, thumbY + 132f, artist)

    return CardLayout(bitmap.width, bitmap.height, bitmap, place(plan, CARD_MARGIN, bodyTop))
}

private fun layoutStory(
    context: Context,
    type: Fonts,
    card: LyricsShareRequest,
    cover: Bitmap?,
    showLogo: Boolean,
    transparent: Boolean,
): CardLayout {
    val height = MAX_CARD_H
    val bitmap = Bitmap.createBitmap(CARD_W, height.roundToInt(), Bitmap.Config.ARGB_8888)
    val canvas = Canvas(bitmap)
    if (!transparent) drawPlayerBackdrop(canvas, card.backdrop, height)

    val left = (CARD_W - STORY_PANEL_W) / 2f
    val contentW = STORY_PANEL_W - STORY_PAD * 2
    val bandH = STORY_BAND_PAD * 2 + STORY_THUMB
    val lyricRoom = STORY_PANEL_MAX_H - STORY_PAD * 2 - bandH
    val plan = fittestPlan(type, card.lines, lyricRoom, contentW, STORY_LADDER)
    val panelH = STORY_PAD + plan.content + STORY_PAD + bandH
    val top = (height - panelH) / 2f
    val panel = RectF(left, top, left + STORY_PANEL_W, top + panelH)

    val fill = Paint(Paint.ANTI_ALIAS_FLAG)
    fill.color = 0x12000000
    canvas.drawRoundRect(panel, STORY_RADIUS, STORY_RADIUS, fill)
    fill.color = 0x1FFFFFFF
    canvas.drawRoundRect(panel, STORY_RADIUS, STORY_RADIUS, fill)
    val rim = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 2f
        color = 0x1FFFFFFF
    }
    val bandTop = panel.bottom - bandH
    canvas.save()
    canvas.clipPath(Path().apply { addRoundRect(panel, STORY_RADIUS, STORY_RADIUS, Path.Direction.CW) })
    fill.color = 0x1AFFFFFF
    canvas.drawRect(panel.left, bandTop, panel.right, panel.bottom, fill)
    canvas.restore()
    canvas.drawRoundRect(panel, STORY_RADIUS, STORY_RADIUS, rim)

    val x = left + STORY_PAD

    val thumbY = bandTop + STORY_BAND_PAD
    drawArtwork(canvas, cover, card.song.title, x, thumbY, STORY_THUMB, false)
    val textX = x + STORY_THUMB + 28f
    val room = left + STORY_PANEL_W - STORY_PAD - textX
    val title = type.body(36f, Color.WHITE, bold = true)
    val artist = type.body(36f, 0xE6FFFFFF.toInt())
    val lines = if (showLogo) 3 else 2
    val lineH = 44f
    var baseline = thumbY + (STORY_THUMB - lineH * lines) / 2f + lineH - 10f
    canvas.drawText(ellipsised(card.song.title, title, room), textX, baseline, title)
    baseline += lineH
    canvas.drawText(ellipsised(card.song.artist, artist, room), textX, baseline, artist)
    if (showLogo) {
        baseline += lineH
        val brand = type.body(30f, 0x99FFFFFF.toInt(), bold = true)
        val mark = runCatching { ResourcesCompat.getDrawable(context.resources, R.drawable.ic_logo, null) }.getOrNull()
        var brandX = textX
        if (mark != null) {
            val markH = 22f
            val markW = markH * mark.intrinsicWidth / mark.intrinsicHeight.coerceAtLeast(1)
            mark.setTint(0x99FFFFFF.toInt())
            mark.setBounds(
                brandX.toInt(), (baseline - markH).toInt(),
                (brandX + markW).toInt(), baseline.toInt(),
            )
            mark.draw(canvas)
            brandX += markW + 8f
        }
        canvas.drawText(BRAND, brandX, baseline, brand)
    }
    return CardLayout(bitmap.width, bitmap.height, bitmap, place(plan, x, top + STORY_PAD))
}

internal class LyricsCardPainter internal constructor(
    private val layout: CardLayout,
    private val lines: List<LyricsShareLine>,
) {
    val width: Int get() = layout.width
    val height: Int get() = layout.height

    private val basePaint = Paint(Paint.FILTER_BITMAP_FLAG)
    private val scratch = Paint(Paint.ANTI_ALIAS_FLAG or Paint.SUBPIXEL_TEXT_FLAG)
    private val glow = Paint(Paint.ANTI_ALIAS_FLAG or Paint.SUBPIXEL_TEXT_FLAG)
    private val fade = Paint().apply { xfermode = PorterDuffXfermode(PorterDuff.Mode.DST_IN) }
    private val growth = CharGrowth()
    private var cachedCanvas: Canvas? = null
    private var cachedCanvasTarget: Bitmap? = null
    private var cachedBlurRadius: Float = -1f
    private var cachedBlurFilter: BlurMaskFilter? = null

    private fun blurFilterFor(radius: Float): BlurMaskFilter {
        if (radius != cachedBlurRadius || cachedBlurFilter == null) {
            cachedBlurRadius = radius
            cachedBlurFilter = BlurMaskFilter(radius, BlurMaskFilter.Blur.NORMAL)
        }
        return cachedBlurFilter!!
    }

    private val rank = IntArray(lines.size).also { ranks ->
        var next = 0
        lines.forEachIndexed { index, line -> ranks[index] = if (line.isGap) -1 else next++ }
    }

    private val sungStarts = LongArray(lines.count { !it.isGap }).also { starts ->
        var next = 0
        lines.forEach { line ->
            if (!line.isGap) {
                starts[next++] = line.startMs ?: line.timing?.timeMs ?: 0L
            }
        }
    }

    fun render(positionMs: Long?, into: Bitmap? = null): Bitmap {
        val bitmap = into ?: Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        bitmap.eraseColor(Color.TRANSPARENT)
        val canvas = if (cachedCanvasTarget === bitmap) {
            cachedCanvas!!
        } else {
            Canvas(bitmap).also {
                cachedCanvas = it
                cachedCanvasTarget = bitmap
            }
        }
        drawOn(canvas, positionMs)
        return bitmap
    }

    fun drawOn(canvas: Canvas, positionMs: Long?) {
        canvas.drawBitmap(layout.base, 0f, 0f, basePaint)
        val activeRank = positionMs?.let(::activeRank) ?: -1f
        for (placed in layout.rows) drawRow(canvas, placed, positionMs, activeRank)
    }

    private fun activeRank(positionMs: Long): Float {
        if (sungStarts.isEmpty()) return -1f
        val lastIndex = sungStarts.lastIndex
        if (lastIndex == 0) return 0f

        val sFirst = sungStarts[0]
        if (positionMs <= sFirst) return 0f

        for (i in 1..lastIndex) {
            val sPrev = sungStarts[i - 1]
            val sCurr = sungStarts[i]
            val seg = (sCurr - sPrev).coerceAtLeast(1L)
            val handover = minOf(LINE_CROSSFADE_MS * 1.5f, seg * 0.5f).coerceAtLeast(1f)
            val hStart = sCurr - handover * 0.75f
            val hEnd = sCurr + handover * 0.25f

            if (positionMs < hStart) {
                return (i - 1).toFloat()
            }
            if (positionMs <= hEnd) {
                val p = ((positionMs - hStart) / (hEnd - hStart)).coerceIn(0f, 1f)
                return (i - 1).toFloat() + smootherstep(p)
            }
        }

        return lastIndex.toFloat()
    }

    private fun drawRow(canvas: Canvas, placed: PlacedRow, positionMs: Long?, activeRank: Float) {
        val row = placed.row
        val line = lines.getOrNull(row.line)
        val lineRank = rank.getOrNull(row.line) ?: -1
        if (row.isGap) {
            drawGapDots(canvas, placed, line, positionMs)
            return
        }
        if (positionMs == null || line == null || activeRank < 0f || lineRank < 0) {
            canvas.drawText(row.text, placed.x, placed.baseline, row.paint)
            return
        }
        val timing = line.timing
        val distance = kotlin.math.abs(lineRank.toFloat() - activeRank)
        val alpha = row.paint.alpha * falloffAt(distance)
        val start = line.startMs ?: timing?.timeMs ?: 0L
        val swept = timing != null && timing.isWordSynced

        if (!swept) {
            val lineEnd = line.endMs
                ?: lines.getOrNull(row.line + 1)?.let { it.startMs ?: it.timing?.timeMs }
                ?: (start + LINE_CROSSFADE_MS * 4).toLong()

            val lit = when {
                positionMs < start -> {
                    val before = start - positionMs
                    if (before <= LINE_CROSSFADE_MS) {
                        val p = 1f - (before.toFloat() / LINE_CROSSFADE_MS).coerceIn(0f, 1f)
                        UNSUNG_ALPHA + (1f - UNSUNG_ALPHA) * smootherstep(p)
                    } else {
                        UNSUNG_ALPHA
                    }
                }
                positionMs <= lineEnd -> {
                    1f
                }
                else -> {
                    val fadeOut = ((positionMs - lineEnd).toFloat() / LINE_CROSSFADE_MS).coerceIn(0f, 1f)
                    UNSUNG_ALPHA + (1f - UNSUNG_ALPHA) * (1f - smootherstep(fadeOut))
                }
            }

            scratch.set(row.paint)
            scratch.alpha = (alpha * lit).roundToInt()
            if (lit > 0.6f && !row.isSub) {
                val glowAlpha = (alpha * (lit - 0.6f) / 0.4f * 0.4f).roundToInt().coerceIn(0, 255)
                if (glowAlpha > 0) {
                    glow.set(row.paint)
                    glow.alpha = glowAlpha
                    glow.maskFilter = blurFilterFor(row.paint.textSize * GLOW_RATIO)
                    canvas.drawText(row.text, placed.x, placed.baseline, glow)
                }
            }
            canvas.drawText(row.text, placed.x, placed.baseline, scratch)
            return
        }

        val revealedInLine = if (row.isSub) {
            val lead = timing.text.length.coerceAtLeast(1)
            (timing.revealedChars(positionMs) / lead).coerceIn(0f, 1f) * (line.subText?.length ?: 0)
        } else {
            timing.revealedChars(positionMs)
        }
        val revealed = (revealedInLine - row.start).coerceIn(0f, row.text.length.toFloat())
        val sung = positionMs >= timing.endMs

        val fadeOut = if (sung) {
            ((positionMs - timing.endMs).toFloat() / LINE_CROSSFADE_MS).coerceIn(0f, 1f)
        } else {
            0f
        }
        val overlayFactor = if (sung) 1f - smootherstep(fadeOut) else 1f
        val lifts = !row.isSub

        val leadInProgress = if (positionMs < start) {
            val before = start - positionMs
            if (before <= LINE_CROSSFADE_MS) 1f - (before.toFloat() / LINE_CROSSFADE_MS).coerceIn(0f, 1f) else 0f
        } else {
            1f
        }
        val baseAlphaFactor = UNSUNG_ALPHA + (1f - UNSUNG_ALPHA) * 0.45f * smootherstep(leadInProgress)

        if (revealed <= 0f || (sung && overlayFactor <= 0.001f)) {
            scratch.set(row.paint)
            scratch.alpha = (alpha * baseAlphaFactor).roundToInt()
            drawPieces(canvas, placed, scratch, positionMs, timing, lifts, bloom = false)
            return
        }

        val size = row.paint.textSize
        val rowW = row.paint.measureText(row.text)
        val textW = sweepX(row, revealed, if (row.isSub) emptyList() else timing.sweepSpans)
        val top = placed.baseline + row.paint.ascent() - size * HEADROOM_RATIO
        val bottom = placed.baseline + row.paint.descent() + size * HEADROOM_RATIO

        scratch.set(row.paint)
        scratch.alpha = (alpha * baseAlphaFactor).roundToInt()
        drawPieces(canvas, placed, scratch, positionMs, timing, lifts, bloom = false)

        val overlayAlpha = alpha * overlayFactor
        if (overlayAlpha > 0.001f) {
            if (row.rtl) {
                val edge = placed.x + rowW - textW
                val feather = minOf(size * FEATHER_RATIO, (placed.x + rowW - edge).coerceAtLeast(0f))
                val clipLeft = (edge - feather).coerceAtLeast(0f)
                val clipRight = layout.width.toFloat()
                if (clipRight > clipLeft && placed.x + rowW > edge - feather) {
                    val save = canvas.saveLayer(clipLeft, top, clipRight, bottom, null)
                    canvas.clipRect(clipLeft, top, clipRight, bottom)
                    scratch.set(row.paint)
                    scratch.alpha = overlayAlpha.roundToInt().coerceIn(0, 255)
                    drawPieces(canvas, placed, scratch, positionMs, timing, lifts, bloom = true)
                    if (feather > 0.5f) {
                        fade.shader = LinearGradient(
                            edge - feather, 0f, edge, 0f,
                            Color.TRANSPARENT, Color.WHITE, Shader.TileMode.CLAMP,
                        )
                        canvas.drawRect(clipLeft, top, clipRight, bottom, fade)
                    }
                    canvas.restoreToCount(save)
                }
            } else {
                val edge = placed.x + textW
                val feather = minOf(size * FEATHER_RATIO, (edge - placed.x).coerceAtLeast(0f))
                if (edge + feather > placed.x) {
                    val save = canvas.saveLayer(0f, top, edge + feather + 1f, bottom, null)
                    canvas.clipRect(0f, top, edge + feather, bottom)
                    scratch.set(row.paint)
                    scratch.alpha = overlayAlpha.roundToInt().coerceIn(0, 255)
                    drawPieces(canvas, placed, scratch, positionMs, timing, lifts, bloom = true)
                    if (feather > 0.5f) {
                        fade.shader = LinearGradient(
                            edge, 0f, edge + feather, 0f,
                            Color.WHITE, Color.TRANSPARENT, Shader.TileMode.CLAMP,
                        )
                        canvas.drawRect(0f, top, edge + feather + 1f, bottom, fade)
                    }
                    canvas.restoreToCount(save)
                }
            }
        }
    }

    private fun drawGapDots(
        canvas: Canvas,
        placed: PlacedRow,
        line: LyricsShareLine?,
        positionMs: Long?,
    ) {
        val row = placed.row

        if (positionMs == null) {
            canvas.drawText(row.text, placed.x, placed.baseline, row.paint)
            return
        }

        val size = row.paint.textSize
        val dotSize = (size * DOT_TO_TYPE).coerceAtLeast(8f)
        val dotGap = (size * DOT_GAP_TO_TYPE).coerceAtLeast(4f)
        val radius = dotSize / 2f
        val stride = dotSize + dotGap
        val totalWidth = GAP_DOTS * dotSize + (GAP_DOTS - 1) * dotGap
        val startX = if (row.centered) {
            placed.x - totalWidth / 2f + radius
        } else if (row.rtl) {
            (placed.x + row.paint.measureText(row.text)) - totalWidth + radius
        } else {
            placed.x + radius
        }
        val centerY = placed.baseline - size * 0.65f * 0.30f

        val start = line?.startMs
            ?: lines.take(row.line).lastOrNull { !it.isGap && (it.endMs != null || it.startMs != null) }?.let { it.endMs ?: it.startMs }
        val end = line?.endMs
            ?: lines.drop(row.line + 1).firstOrNull { !it.isGap && it.startMs != null }?.startMs

        scratch.set(row.paint)
        scratch.color = Color.WHITE

        if (start == null || end == null || end <= start) {
            scratch.alpha = (255f * GAP_DOT_REST).roundToInt().coerceIn(0, 255)
            for (dot in 0 until GAP_DOTS) {
                canvas.drawCircle(startX + dot * stride, centerY, radius, scratch)
            }
            return
        }

        val through = when {
            positionMs <= start -> 0f
            positionMs >= end -> 1f
            else -> ((positionMs - start).toFloat() / (end - start)).coerceIn(0f, 1f)
        }

        val standDown = if (positionMs >= end) {
            val fade = ((positionMs - end).toFloat() / LINE_CROSSFADE_MS).coerceIn(0f, 1f)
            1f - smootherstep(fade)
        } else {
            1f
        }

        val blurFilter = blurFilterFor(size * GLOW_RATIO)

        for (dot in 0 until GAP_DOTS) {
            val dotOrder = if (row.rtl) (GAP_DOTS - 1 - dot) else dot
            val lit = ((through * GAP_DOTS - dotOrder).coerceIn(0f, 1f) * standDown).coerceIn(0f, 1f)
            val dotAlpha = GAP_DOT_REST + (1f - GAP_DOT_REST) * lit
            val alphaInt = (255f * dotAlpha).roundToInt().coerceIn(0, 255)
            val cx = startX + dot * stride

            val scale = 0.88f + 0.12f * lit
            val dotRadius = radius * scale

            if (lit > 0.05f) {
                glow.set(row.paint)
                glow.color = Color.WHITE
                glow.alpha = (alphaInt * 0.55f * lit).roundToInt().coerceIn(0, 255)
                glow.maskFilter = blurFilter
                canvas.drawCircle(cx, centerY, dotRadius, glow)
            }

            scratch.alpha = alphaInt
            canvas.drawCircle(cx, centerY, dotRadius, scratch)
        }
    }

    private fun drawPieces(
        canvas: Canvas,
        placed: PlacedRow,
        paint: Paint,
        positionMs: Long,
        timing: LyricLine,
        lifts: Boolean,
        bloom: Boolean,
    ) {
        val row = placed.row
        val text = row.text
        if (row.rtl) {
            if (bloom) {
                glow.set(paint)
                glow.alpha = (paint.alpha * 0.45f).roundToInt().coerceIn(0, 255)
                glow.maskFilter = blurFilterFor(paint.textSize * GLOW_RATIO)
                canvas.drawText(text, placed.x, placed.baseline, glow)
            }
            canvas.drawText(text, placed.x, placed.baseline, paint)
            return
        }
        if (!lifts || !timing.isLifted(positionMs)) {
            canvas.drawText(text, placed.x, placed.baseline, paint)
            return
        }
        val size = paint.textSize
        val rise = size * RISE_RATIO
        val rowStart = row.start
        val rowEnd = rowStart + text.length

        val hasMotion = timing.wordSpans.indices.any { index ->
            val span = timing.wordSpans[index]
            val from = maxOf(span.first, rowStart) - rowStart
            val to = minOf(span.last + 1, rowEnd) - rowStart
            if (to <= from) return@any false
            val grow = timing.growingAt(index)
            val isGrown = grow != null && positionMs >= grow.startMs && positionMs <= grow.restsAtMs
            isGrown || timing.wordLift(index, positionMs) > 0.001f
        }
        if (!hasMotion) {
            canvas.drawText(text, placed.x, placed.baseline, paint)
            return
        }

        val top = placed.baseline + paint.ascent() - size * HEADROOM_RATIO
        val bottom = placed.baseline + paint.descent() + size * HEADROOM_RATIO

        fun splitAt(k: Int): Float {
            if (k <= 0) return placed.x - 4f
            if (k >= text.length) return layout.width.toFloat()
            val here = placed.x + paint.measureText(text, 0, k)
            if (text[k - 1].isWhitespace()) {
                val prev = placed.x + paint.measureText(text, 0, k - 1)
                return (prev + here) / 2f
            } else if (text[k].isWhitespace()) {
                val next = placed.x + paint.measureText(text, 0, (k + 1).coerceAtMost(text.length))
                return (here + next) / 2f
            }
            return here
        }

        fun run(from: Int, to: Int, dy: Float) {
            if (to <= from) return
            val clipLeft = splitAt(from)
            val clipRight = splitAt(to)
            if (clipLeft >= clipRight) return
            canvas.save()
            canvas.clipRect(clipLeft, top + minOf(0f, dy), clipRight, bottom + maxOf(0f, dy))
            canvas.drawText(text, placed.x, placed.baseline + dy, paint)
            canvas.restore()
        }

        val blurFilter = if (bloom) blurFilterFor(size * GLOW_RATIO) else null
        val centerY = placed.baseline + (paint.ascent() + paint.descent()) / 2f

        val hasComplex = text.hasComplexScript()
        var cursor = 0
        timing.wordSpans.forEachIndexed { index, span ->
            val from = maxOf(span.first, rowStart) - rowStart
            val to = minOf(span.last + 1, rowEnd) - rowStart
            if (to <= from) return@forEachIndexed

            val grow = if (hasComplex) null else timing.growingAt(index)
            val isGrown = grow != null && positionMs >= grow.startMs && positionMs <= grow.restsAtMs
            val lift = timing.wordLift(index, positionMs)

            if (!isGrown && lift <= 0.001f) {
                return@forEachIndexed
            }

            run(cursor, from, 0f)

            if (isGrown && grow != null) {
                for (k in from until to) {
                    val letter = rowStart + k - span.first
                    grow.sampleInto(letter, positionMs, growth)
                    val charLeft = placed.x + paint.measureText(text, 0, k)
                    val charRight = placed.x + paint.measureText(text, 0, k + 1)
                    val charW = charRight - charLeft
                    val dx = growth.shift * size
                    val dy = -growth.rise * rise
                    val overhang = (charW * (growth.scale - 1f)) / 2f
                    canvas.save()
                    canvas.translate(dx, dy)
                    canvas.clipRect(charLeft - overhang, top, charRight + overhang, bottom)
                    canvas.scale(growth.scale, growth.scale, charLeft + charW / 2f, centerY)
                    if (bloom && growth.bloom > 0.01f && blurFilter != null) {
                        glow.set(paint)
                        glow.alpha = (paint.alpha * growth.bloom.coerceAtMost(1f)).roundToInt()
                        glow.maskFilter = blurFilter
                        canvas.drawText(text, placed.x, placed.baseline, glow)
                    }
                    canvas.drawText(text, placed.x, placed.baseline, paint)
                    canvas.restore()
                }
            } else {
                run(from, to, -lift * rise)
            }
            cursor = to
        }
        run(cursor, text.length, 0f)
    }

    private fun sweepX(row: Row, chars: Float, spans: List<IntRange>): Float {
        val text = row.text
        val paint = row.paint
        if (text.isEmpty() || chars <= 0f) return 0f
        if (chars >= text.length) return paint.measureText(text)

        val rowStart = row.start
        val rowEnd = rowStart + text.length

        val rowSpans: List<IntRange> = if (spans.isNotEmpty()) {
            spans.mapNotNull { span ->
                val s = maxOf(span.first, rowStart) - rowStart
                val e = minOf(span.last + 1, rowEnd) - rowStart
                if (e > s) s until e else null
            }
        } else {
            wordRangesOf(text)
        }

        if (rowSpans.isEmpty()) {
            val totalW = paint.measureText(text)
            return totalW * (chars / text.length.toFloat()).coerceIn(0f, 1f)
        }

        val at = chars.coerceIn(0f, text.length.toFloat())

        for (span in rowSpans) {
            val s = span.first
            val e = span.last + 1
            if (at in s.toFloat()..e.toFloat()) {
                val fromX = paint.measureText(text, 0, s)
                val toX = paint.measureText(text, 0, e)
                val p = if (e > s) (at - s) / (e - s).toFloat() else 0f
                return fromX + (toX - fromX) * p
            }
        }

        for (i in 0 until rowSpans.size - 1) {
            val endPrev = rowSpans[i].last + 1
            val startNext = rowSpans[i + 1].first
            if (at in endPrev.toFloat()..startNext.toFloat()) {
                val fromX = paint.measureText(text, 0, endPrev)
                val toX = paint.measureText(text, 0, startNext)
                val p = if (startNext > endPrev) (at - endPrev) / (startNext - endPrev).toFloat() else 0f
                return fromX + (toX - fromX) * p
            }
        }

        val firstStart = rowSpans.first().first
        if (at < firstStart) {
            val toX = paint.measureText(text, 0, firstStart)
            val p = if (firstStart > 0) at / firstStart.toFloat() else 0f
            return toX * p
        }

        val lastEnd = rowSpans.last().last + 1
        val fromX = paint.measureText(text, 0, lastEnd)
        val toX = paint.measureText(text)
        val p = if (text.length > lastEnd) (at - lastEnd) / (text.length - lastEnd).toFloat() else 0f
        return fromX + (toX - fromX) * p
    }
}

internal fun renderLyricsShareBackdrop(card: LyricsShareRequest, height: Int): Bitmap {
    val bitmap = Bitmap.createBitmap(CARD_W, height, Bitmap.Config.ARGB_8888)
    drawPlayerBackdrop(Canvas(bitmap), card.backdrop, height.toFloat())
    return bitmap
}

private fun drawPlayerBackdrop(canvas: Canvas, backdrop: ImageBitmap?, height: Float) {
    canvas.drawColor(Color.BLACK)
    val source = backdrop?.asAndroidBitmap() ?: return
    val image = if (source.config == Bitmap.Config.HARDWARE) {
        source.copy(Bitmap.Config.ARGB_8888, false) ?: return
    } else {
        source
    }
    val scale = maxOf(CARD_W / image.width.toFloat(), height / image.height)
    val w = image.width * scale
    val h = image.height * scale
    val dst = RectF((CARD_W - w) / 2f, (height - h) / 2f, (CARD_W + w) / 2f, (height + h) / 2f)
    canvas.drawBitmap(image, null, dst, Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG))
}

internal class Row internal constructor(
    val text: String,
    val paint: Paint,
    val height: Float,
    val gapBefore: Float,
    val centered: Boolean = false,
    val isGap: Boolean = false,
    val line: Int = -1,
    val start: Int = 0,
    val isSub: Boolean = false,
    val rtl: Boolean = false,
)

private class Plan(val rows: List<Row>, val ascent: Float, val width: Float = CARD_CONTENT_W) {
    val content: Float
        get() = ascent + rows.fold(0f) { total, row -> total + row.gapBefore + row.height }
}

private fun fittestPlan(
    type: Fonts,
    lines: List<LyricsShareLine>,
    room: Float,
    width: Float = CARD_CONTENT_W,
    ladder: FloatArray = FIT_LADDER,
): Plan {
    for (size in ladder) {
        val plan = planAt(type, lines, size, width)
        if (plan.content <= room) return plan
    }
    return planAt(type, lines, ladder.last(), width)
}

private fun planAt(type: Fonts, lines: List<LyricsShareLine>, size: Float, width: Float): Plan {
    val primary = type.heading(size, Color.WHITE).apply { letterSpacing = TRACKING }
    val subSize = (size * SUB_RATIO).coerceAtLeast(SUB_FLOOR)
    val secondary = type.heading(subSize, SUB_COLOR).apply { letterSpacing = SUB_TRACKING }

    fun paintFor(base: Paint, text: String, rtl: Boolean): Paint =
        if ((rtl || text.hasComplexScript()) && base.letterSpacing != 0f) {
            Paint(base).apply { letterSpacing = 0f }
        } else {
            base
        }

    val cardIsRtl = lines.any { !it.isGap && isRtl(it.text) }
    val rows = mutableListOf<Row>()
    lines.forEachIndexed { index, line ->
        if (line.isGap) {
            val marker = type.body(size * 0.65f, 0x66FFFFFF.toInt())
            val markerHeight = marker.descent() - marker.ascent()
            val gapRtl = lines.getOrNull(index - 1)?.text?.let(::isRtl)
                ?: lines.getOrNull(index + 1)?.text?.let(::isRtl)
                ?: cardIsRtl
            rows += Row("(...)", marker, markerHeight, 0f, isGap = true, line = index, rtl = gapRtl)
            return@forEachIndexed
        }
        var firstOfLine = true
        fun add(text: String, paint: Paint, height: Float, start: Int, isSub: Boolean, rtl: Boolean) {
            val gap = when {
                rows.isEmpty() -> 0f
                firstOfLine && index > 0 -> size * 0.55f
                else -> 0f
            }
            rows += Row(text, paint, height, gap, line = index, start = start, isSub = isSub, rtl = rtl)
            firstOfLine = false
        }
        val lineRtl = isRtl(line.text)
        fun rows(source: String, paint: Paint, height: Float, isSub: Boolean) {
            val rtl = isRtl(source)
            val effectivePaint = paintFor(paint, source, rtl)
            var cursor = 0
            wrap(source, effectivePaint, width).forEach { piece ->
                val at = source.indexOf(piece, cursor).takeIf { it >= 0 } ?: cursor
                cursor = at + piece.length
                add(piece, effectivePaint, height, at, isSub, rtl)
            }
        }
        val lead = if (lineRtl || line.text.hasComplexScript()) size * 1.30f else size * LEAD
        rows(line.text, primary, lead, isSub = false)
        val sub = line.subText
        if (!sub.isNullOrBlank() && sub != line.text) {
            val subLead = if (isRtl(sub) || sub.hasComplexScript()) subSize * 1.30f else subSize * SUB_LEAD
            rows(sub, secondary, subLead, isSub = true)
        }
    }
    return Plan(rows, -primary.ascent(), width)
}

private fun wrap(text: String, paint: Paint, width: Float): List<String> {
    val source = text.trim()
    if (source.isEmpty()) return listOf("")

    val out = mutableListOf<String>()
    var rest = source
    while (rest.isNotEmpty()) {
        val fit = paint.breakText(rest, true, width, null)
        if (fit <= 0) {
            out += rest
            break
        }
        val space = rest.lastIndexOf(' ', fit - 1)
        val take = if (space > 0 && fit < rest.length) space else fit
        if (take <= 0) {
            out += rest
            break
        }
        out += rest.substring(0, take).trimEnd()
        rest = rest.substring(take).trimStart()
    }
    return out.filter { it.isNotEmpty() }.ifEmpty { listOf("") }
}

private const val CARD_W = 1080

private const val MAX_CARD_H = 1920f

private const val CARD_MARGIN = 72f
private const val CARD_CONTENT_W = CARD_W - CARD_MARGIN * 2

private const val LOGO_GAP = 20f
private const val BRAND = "Ciel"

private const val HEADER_BASELINE = 132f
private const val HEADER_BOTTOM = 170f

private const val GAP_ABOVE_BODY = 20f
private const val GAP_BELOW_BODY = 20f

private const val FOOTER_THUMB = 160f
private const val FOOTER_PAD = 96f

private const val SUB_FLOOR = 24f

private const val UNSUNG_ALPHA = 0.45f

private val LINE_FALLOFF = floatArrayOf(1f, 0.70f, 0.52f, 0.40f, 0.32f)

private const val LINE_CROSSFADE_MS = 450f

private fun smootherstep(t: Float): Float {
    val p = t.coerceIn(0f, 1f)
    return p * p * p * (p * (p * 6f - 15f) + 10f)
}

private fun falloffAt(distance: Float): Float {
    val d = distance.coerceIn(0f, LINE_FALLOFF.lastIndex.toFloat())
    val i0 = d.toInt()
    val i1 = minOf(i0 + 1, LINE_FALLOFF.lastIndex)
    val frac = d - i0
    val smoothFrac = frac * frac * (3f - 2f * frac)
    return LINE_FALLOFF[i0] + (LINE_FALLOFF[i1] - LINE_FALLOFF[i0]) * smoothFrac
}

private const val FEATHER_RATIO = 30f / 34f

private const val RISE_RATIO = 2f / 34f

private const val HEADROOM_RATIO = 0.45f

private fun Char.isComplexScript(): Boolean =
    this in '֐'..'᯿' || this in '\u1CD0'..'\u1CFF' || this in '\uA8E0'..'\uA8FF' || this in '\u200C'..'\u200D' ||
    this.code in 0x0600..0x06FF || this.code in 0x0750..0x077F ||
    this.code in 0x08A0..0x08FF || this.code in 0xFB50..0xFDFF ||
    this.code in 0xFE70..0xFEFF

private fun String.hasComplexScript(): Boolean =
    any { it.isComplexScript() }

private fun wordRangesOf(text: String): List<IntRange> {
    val ranges = mutableListOf<IntRange>()
    var start = -1
    for (i in text.indices) {
        if (!text[i].isWhitespace()) {
            if (start < 0) start = i
        } else {
            if (start >= 0) {
                ranges += start until i
                start = -1
            }
        }
    }
    if (start >= 0) ranges += start until text.length
    return ranges
}

private const val GLOW_RATIO = 6f / 34f

internal fun isRtl(text: String): Boolean {
    var rtlCount = 0
    var ltrCount = 0
    for (ch in text) {
        val code = ch.code
        if (code in 0xFB1D..0xFB4F || code in 0x0600..0x06FF || code in 0x0750..0x077F ||
            code in 0x08A0..0x08FF || code in 0xFB50..0xFDFF || code in 0xFE70..0xFEFF
        ) {
            rtlCount++
            continue
        }
        when (Character.getDirectionality(ch)) {
            Character.DIRECTIONALITY_RIGHT_TO_LEFT,
            Character.DIRECTIONALITY_RIGHT_TO_LEFT_ARABIC -> rtlCount++
            Character.DIRECTIONALITY_LEFT_TO_RIGHT -> ltrCount++
        }
    }
    return if (rtlCount != 0 || ltrCount != 0) {
        rtlCount > ltrCount
    } else {
        !java.text.Bidi(text, java.text.Bidi.DIRECTION_DEFAULT_LEFT_TO_RIGHT).baseIsLeftToRight()
    }
}

private const val GAP_MARKER_OFFSET = 0.18f

private const val DOT_TO_TYPE = 0.38f
private const val DOT_GAP_TO_TYPE = 0.16f

private const val GAP_DOTS = 3
private const val GAP_DOT_REST = 0.25f

private val FIT_LADDER = floatArrayOf(96f, 88f, 80f, 72f, 64f, 56f, 50f, 44f, 38f, 32f)

private const val STORY_PANEL_W = 760f

private const val STORY_PANEL_MAX_H = 1280f
private const val STORY_PAD = 52f
private const val STORY_RADIUS = 44f
private const val STORY_THUMB = 128f
private const val STORY_BAND_PAD = 40f

private val STORY_LADDER = floatArrayOf(60f, 56f, 52f, 48f, 44f, 40f, 36f, 32f)

private const val TRACKING = -0.7f / 34f

private const val SUB_TRACKING = -0.7f / 20f

private const val LEAD = 41f / 34f
private const val SUB_LEAD = 25f / 20f

private const val SUB_RATIO = 20f / 34f
private val SUB_COLOR = 0xD9FFFFFF.toInt()
