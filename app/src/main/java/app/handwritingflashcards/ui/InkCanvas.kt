package app.handwritingflashcards.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.input.pointer.PointerType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.dp
import app.handwritingflashcards.core.Ink
import app.handwritingflashcards.core.InkStroke

/**
 * Renders (and optionally edits) one card side. Strokes are stored in card-width units,
 * so the same data draws identically at any size, e.g. as a list thumbnail.
 * By default only a stylus (or mouse) draws; finger input is opt-in for palm rejection.
 */
@OptIn(ExperimentalComposeUiApi::class)
@Composable
fun InkCanvas(
    ink: Ink,
    modifier: Modifier = Modifier,
    editable: Boolean = false,
    allowTouch: Boolean = false,
    penWidth: Float = 0.005f,
    penColor: Int = 0xFF000000.toInt(),
    pressureLight: Float = 0.1f,
    pressureHard: Float = 0.9f,
    eraserRadius: Float = 0.03f,
    eraserMode: Boolean = false,
    onInkChange: (Ink) -> Unit = {},
) {
    var live by remember { mutableStateOf(emptyList<Float>()) }
    val latestInk by rememberUpdatedState(ink)
    val latestChange by rememberUpdatedState(onInkChange)
    val latestWidth by rememberUpdatedState(penWidth)
    val latestColor by rememberUpdatedState(penColor)

    val input = if (!editable) Modifier else Modifier.pointerInput(allowTouch) {
        awaitEachGesture {
            val down = awaitFirstDown(requireUnconsumed = false)
            val erasing = down.type == PointerType.Eraser || eraserMode
            val accepted = erasing || down.type == PointerType.Stylus || down.type == PointerType.Mouse ||
                (allowTouch && down.type == PointerType.Touch)
            if (!accepted) return@awaitEachGesture
            val w = size.width.toFloat()
            val maxY = 1f / latestInk.aspect
            fun norm(pos: Offset) = Offset(
                (pos.x / w).coerceIn(0f, 1f),
                (pos.y / w).coerceIn(0f, maxY),
            )
            // Eraser end of the stylus removes whole strokes it touches.
            fun eraseAt(pos: Offset) {
                val p = norm(pos)
                val kept = latestInk.strokes.filter { stroke ->
                    var i = 0
                    var hit = false
                    while (!hit && i + 1 < stroke.p.size) {
                        val dx = stroke.p[i] - p.x
                        val dy = stroke.p[i + 1] - p.y
                        if (dx * dx + dy * dy < eraserRadius * eraserRadius) hit = true
                        i += 2
                    }
                    !hit
                }
                if (kept.size != latestInk.strokes.size) latestChange(latestInk.copy(strokes = kept))
            }
            val pts = mutableListOf<Float>()
            val pressures = mutableListOf<Float>()
            fun addPoint(pos: Offset, pressure: Float, force: Boolean = false) {
                val p = norm(pos)
                // Thin points: keep storage and e-ink redraw cost bounded.
                if (!force && pts.size >= 2) {
                    val dx = p.x - pts[pts.size - 2]
                    val dy = p.y - pts[pts.size - 1]
                    if (dx * dx + dy * dy < 0.000004f) return
                }
                pts += p.x; pts += p.y
                pressures += pressure.coerceIn(0f, 1f)
            }
            if (erasing) eraseAt(down.position) else addPoint(down.position, down.pressure, force = true)
            live = pts.toList()
            down.consume()
            var lastPos = down.position
            while (true) {
                val change = awaitPointerEvent().changes.firstOrNull { it.id == down.id } ?: break
                if (!change.pressed) { lastPos = change.position; break }
                if (erasing) {
                    change.historical.forEach { eraseAt(it.position) }
                    eraseAt(change.position)
                } else {
                    change.historical.forEach { addPoint(it.position, change.pressure) }
                    addPoint(change.position, change.pressure)
                    live = pts.toList()
                }
                lastPos = change.position
                change.consume()
            }
            if (!erasing) {
                addPoint(lastPos, pressures.lastOrNull() ?: 0.5f, force = pts.size < 4)
                if (pts.isNotEmpty()) {
                    latestChange(
                        latestInk.copy(
                            strokes = latestInk.strokes + InkStroke(
                                pts.toList(), pressures.toList(), latestWidth, latestColor,
                            ),
                        ),
                    )
                }
            }
            live = emptyList()
        }
    }

    Canvas(modifier.aspectRatio(ink.aspect).background(Color.White).border(2.dp, Color.Black).then(input)) {
        val w = size.width
        drawTemplate(ink, w)
        ink.strokes.forEach { drawStroke(it, w, pressureLight, pressureHard) }
        if (live.isNotEmpty()) drawStroke(InkStroke(live, w = penWidth, c = penColor), w, pressureLight, pressureHard)
    }
}

private fun DrawScope.drawStroke(stroke: InkStroke, w: Float, light: Float, hard: Float) {
    val p = stroke.p
    if (p.size < 2) return
    val color = Color(stroke.c)
    if (p.size < 4) {
        drawCircle(color, stroke.widthAt(0, light, hard) * w, Offset(p[0] * w, p[1] * w))
        return
    }
    // Segment by segment so pressure can shape the width along the stroke.
    var i = 0
    while (i + 3 < p.size) {
        drawLine(
            color,
            Offset(p[i] * w, p[i + 1] * w),
            Offset(p[i + 2] * w, p[i + 3] * w),
            strokeWidth = stroke.widthAt(i / 2, light, hard) * w,
            cap = StrokeCap.Round,
        )
        i += 2
    }
}


private fun DrawScope.drawTemplate(ink: Ink, w: Float) {
    if (ink.bg == 0) return
    val spacing = w * when (ink.bgSize) { 0 -> 0.045f; 2 -> 0.11f; else -> 0.07f }
    val color = Color(0xFF555555)
    val h = size.height
    var y = spacing
    while (y < h) {
        when (ink.bg) {
            1, 2 -> drawLine(color, Offset(0f, y), Offset(w, y), strokeWidth = 2f)
            3 -> {
                var x = spacing
                while (x < w) { drawCircle(color, 3.5f, Offset(x, y)); x += spacing }
            }
        }
        y += spacing
    }
    if (ink.bg == 2) {
        var x = spacing
        while (x < w) { drawLine(color, Offset(x, 0f), Offset(x, h), strokeWidth = 2f); x += spacing }
    }
}
