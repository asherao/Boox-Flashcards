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
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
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
@Composable
fun InkCanvas(
    ink: Ink,
    modifier: Modifier = Modifier,
    editable: Boolean = false,
    allowTouch: Boolean = false,
    onInkChange: (Ink) -> Unit = {},
) {
    var live by remember { mutableStateOf(emptyList<Float>()) }
    val latestInk by rememberUpdatedState(ink)
    val latestChange by rememberUpdatedState(onInkChange)

    val input = if (!editable) Modifier else Modifier.pointerInput(allowTouch) {
        awaitEachGesture {
            val down = awaitFirstDown(requireUnconsumed = false)
            val accepted = down.type == PointerType.Stylus || down.type == PointerType.Mouse ||
                (allowTouch && down.type == PointerType.Touch)
            if (!accepted) return@awaitEachGesture
            val w = size.width.toFloat()
            val pts = mutableListOf(down.position.x / w, down.position.y / w)
            live = pts.toList()
            down.consume()
            while (true) {
                val change = awaitPointerEvent().changes.firstOrNull { it.id == down.id } ?: break
                if (!change.pressed) break
                change.historical.forEach { pts += it.position.x / w; pts += it.position.y / w }
                pts += change.position.x / w; pts += change.position.y / w
                change.consume()
                live = pts.toList()
            }
            latestChange(latestInk.copy(strokes = latestInk.strokes + InkStroke(pts.toList())))
            live = emptyList()
        }
    }

    Canvas(modifier.aspectRatio(ink.aspect).background(Color.White).border(2.dp, Color.Black).then(input)) {
        val w = size.width
        val style = Stroke(width = w * 0.005f, cap = StrokeCap.Round, join = StrokeJoin.Round)
        ink.strokes.forEach { drawPoints(it.p, w, style) }
        if (live.isNotEmpty()) drawPoints(live, w, style)
    }
}

private fun DrawScope.drawPoints(p: List<Float>, w: Float, style: Stroke) {
    if (p.size < 2) return
    if (p.size < 4) {
        drawCircle(Color.Black, style.width, Offset(p[0] * w, p[1] * w))
        return
    }
    val path = Path().apply {
        moveTo(p[0] * w, p[1] * w)
        var i = 2
        while (i + 1 < p.size) { lineTo(p[i] * w, p[i + 1] * w); i += 2 }
    }
    drawPath(path, Color.Black, style = style)
}
