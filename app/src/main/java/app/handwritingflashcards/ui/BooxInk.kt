package app.handwritingflashcards.ui

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Rect
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.view.View
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.viewinterop.AndroidView
import app.handwritingflashcards.core.Ink
import app.handwritingflashcards.core.InkStroke
import com.onyx.android.sdk.api.device.epd.EpdController
import com.onyx.android.sdk.api.device.epd.UpdateMode
import com.onyx.android.sdk.data.note.TouchPoint
import com.onyx.android.sdk.pen.RawInputCallback
import com.onyx.android.sdk.pen.TouchHelper
import com.onyx.android.sdk.pen.data.TouchPointList

/** True on Onyx/Boox hardware, where the raw-ink path exists. */
fun isOnyxDevice(): Boolean {
    val fields = listOf(Build.MANUFACTURER, Build.BRAND, Build.MODEL, Build.DEVICE)
    return fields.any { f ->
        val v = f?.lowercase().orEmpty()
        "onyx" in v || "boox" in v
    }
}

/** Quality (GU) refresh of a whole view, e.g. on study page turn. No-op off Boox. */
fun refreshEink(view: View) {
    if (!isOnyxDevice() || view.width <= 0 || view.height <= 0) return
    try {
        EpdController.refreshScreenRegion(view, 0, 0, view.width, view.height, UpdateMode.GU)
    } catch (e: Throwable) {
        // Refresh control is best-effort; never crash the UI for it.
    }
}

/**
 * Editor canvas using the Onyx raw-ink path: the firmware draws live ink in
 * fast scribble mode, and finished strokes are committed as the same vector
 * [Ink] the Compose canvas produces. Falls back via [onDiag] reporting
 * FAILED/error so the caller can swap in the Compose canvas.
 *
 * Lessons carried from Maker Place on Note Air3C: arm only once laid out and
 * visible, limit rect is view-relative, settings apply at activation (apply
 * config before and after openRawDrawing), dedupe the point stream (the SDK
 * can deliver points live and again as a list), force-disarm when hidden or
 * detached so ink never draws over other screens.
 */
@Composable
fun BooxInkCanvas(
    ink: Ink,
    modifier: Modifier = Modifier,
    armed: Boolean = true,
    penWidth: Float = 0.005f,
    penColor: Int = 0xFF000000.toInt(),
    pressureLight: Float = 0.1f,
    pressureHard: Float = 0.9f,
    eraserRadius: Float = 0.03f,
    eraserMode: Boolean = false,
    onInkChange: (Ink) -> Unit,
    onDiag: (String) -> Unit,
    onUndoGesture: () -> Unit = {},
    onHover: (Boolean) -> Unit = {},
) {
    AndroidView(
        factory = { RawInkView(it) },
        modifier = modifier.aspectRatio(ink.aspect),
        update = { view ->
            view.ink = ink
            view.setPen(penWidth, if (eraserMode) 0xFFFFFFFF.toInt() else penColor)
            view.pressureLight = pressureLight
            view.pressureHard = pressureHard
            view.setArmed(armed)
            view.onStroke = { stroke ->
                if (eraserMode) {
                    val kept = ink.strokes.filter { !strokeTouched(it, stroke.p, eraserRadius) }
                    if (kept.size != ink.strokes.size) onInkChange(ink.copy(strokes = kept))
                } else onInkChange(ink.copy(strokes = ink.strokes + stroke))
            }
            view.onErase = { points ->
                val kept = ink.strokes.filter { stroke -> !strokeTouched(stroke, points, eraserRadius) }
                if (kept.size != ink.strokes.size) onInkChange(ink.copy(strokes = kept))
            }
            view.onDiag = onDiag
            view.onUndoGesture = onUndoGesture
            view.onHover = onHover
        },
    )
}

private fun strokeTouched(stroke: InkStroke, erasePoints: List<Float>, radius: Float): Boolean {
    var i = 0
    while (i + 1 < stroke.p.size) {
        var j = 0
        while (j + 1 < erasePoints.size) {
            val dx = stroke.p[i] - erasePoints[j]
            val dy = stroke.p[i + 1] - erasePoints[j + 1]
            if (dx * dx + dy * dy < radius * radius) return true
            j += 2
        }
        i += 2
    }
    return false
}

private class RawInkView(context: Context) : View(context) {
    var ink: Ink = Ink()
        set(value) {
            if (field != value) {
                field = value
                invalidate()
            }
        }
    var onStroke: ((InkStroke) -> Unit)? = null
    var onErase: ((List<Float>) -> Unit)? = null
    var onDiag: ((String) -> Unit)? = null
    var onUndoGesture: (() -> Unit)? = null
    var onHover: ((Boolean) -> Unit)? = null
    private var hoverEvents = 0
    private var armCount = 0

    /** Stylus hover over the canvas arms raw ink; leaving disarms it. */
    override fun onHoverEvent(event: android.view.MotionEvent): Boolean {
        val stylus = event.getToolType(0) == android.view.MotionEvent.TOOL_TYPE_STYLUS ||
            event.getToolType(0) == android.view.MotionEvent.TOOL_TYPE_ERASER
        if (stylus) {
            when (event.actionMasked) {
                android.view.MotionEvent.ACTION_HOVER_ENTER -> {
                    hoverEvents++; onHover?.invoke(true); reportDiag(if (armed) "armed" else "hover")
                }
                android.view.MotionEvent.ACTION_HOVER_EXIT -> {
                    hoverEvents++; onHover?.invoke(false); reportDiag("disarmed")
                }
            }
        }
        return super.onHoverEvent(event)
    }

    /** Two-finger tap = undo, usable while raw ink is armed. */
    override fun onTouchEvent(event: android.view.MotionEvent): Boolean {
        if (event.actionMasked == android.view.MotionEvent.ACTION_POINTER_DOWN &&
            event.pointerCount == 2
        ) {
            onUndoGesture?.invoke()
            return true
        }
        return super.onTouchEvent(event)
    }

    var pressureLight = 0.1f
    var pressureHard = 0.9f
    private var penWidth = 0.005f
    private var penColor = 0xFF000000.toInt()

    /** Pen settings apply at activation, so a change re-arms. */
    fun setPen(width: Float, color: Int) {
        if (penWidth == width && penColor == color) return
        penWidth = width
        penColor = color
        if (armed) { disarm(); post { arm() } }
    }

    private var helper: TouchHelper? = null
    private var armed = false
    private var wantArmed = true

    /**
     * Raw ink captures the pen window-wide while armed, so controls outside
     * the canvas stop receiving pen taps. Arm only in explicit writing mode.
     */
    fun setArmed(value: Boolean) {
        if (wantArmed == value && (value == armed || !value)) return
        wantArmed = value
        if (value) post { arm() } else {
            disarm()
            reportDiag("disarmed")
            invalidate()
            rootView?.let { refreshEink(it) }
        }
    }
    private var scribbleOn = false
    private var strokesCommitted = 0
    private val mainHandler = Handler(Looper.getMainLooper())

    private val rawPoints = ArrayList<TouchPoint>()
    private val erasePoints = ArrayList<TouchPoint>()
    private val seen = HashSet<Long>()
    private var lastTs = Long.MIN_VALUE

    private val borderPaint = Paint().apply {
        color = Color.BLACK
        style = Paint.Style.STROKE
        strokeWidth = 2f * resources.displayMetrics.density
    }
    private val inkPaint = Paint().apply {
        color = Color.BLACK
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
        isAntiAlias = true
    }
    private val dotPaint = Paint().apply { color = Color.BLACK; style = Paint.Style.FILL }

    override fun onDraw(canvas: Canvas) {
        canvas.drawColor(Color.WHITE)
        val w = width.toFloat()
        if (w <= 0f) return
        drawTemplate(canvas, w)
        for (stroke in ink.strokes) drawStroke(canvas, stroke, w)
        canvas.drawRect(0f, 0f, width.toFloat(), height.toFloat(), borderPaint)
    }

    private val templatePaint = Paint().apply {
        color = 0xFF555555.toInt(); strokeWidth = 2f; style = Paint.Style.STROKE
    }
    private val dotTemplatePaint = Paint().apply {
        color = 0xFF555555.toInt(); style = Paint.Style.FILL
    }

    private fun drawTemplate(canvas: Canvas, w: Float) {
        if (ink.bg == 0) return
        val spacing = w * when (ink.bgSize) { 0 -> 0.045f; 2 -> 0.11f; else -> 0.07f }
        val h = height.toFloat()
        var y = spacing
        while (y < h) {
            when (ink.bg) {
                1, 2 -> canvas.drawLine(0f, y, w, y, templatePaint)
                3 -> {
                    var x = spacing
                    while (x < w) { canvas.drawCircle(x, y, 3.5f, dotTemplatePaint); x += spacing }
                }
            }
            y += spacing
        }
        if (ink.bg == 2) {
            var x = spacing
            while (x < w) { canvas.drawLine(x, 0f, x, h, templatePaint); x += spacing }
        }
    }

    private fun drawStroke(canvas: Canvas, stroke: InkStroke, w: Float) {
        val p = stroke.p
        if (p.size < 2) return
        inkPaint.color = stroke.c
        dotPaint.color = stroke.c
        if (p.size < 4) {
            canvas.drawCircle(p[0] * w, p[1] * w, stroke.widthAt(0, pressureLight, pressureHard) * w, dotPaint)
            return
        }
        var i = 0
        while (i + 3 < p.size) {
            inkPaint.strokeWidth = stroke.widthAt(i / 2, pressureLight, pressureHard) * w
            canvas.drawLine(p[i] * w, p[i + 1] * w, p[i + 2] * w, p[i + 3] * w, inkPaint)
            i += 2
        }
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        post { arm() }
        postDelayed({ rootView?.let { refreshEink(it) } }, 350)
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        if (w > 0 && h > 0 && (w != oldw || h != oldh)) post { disarm(); arm() }
    }

    override fun onDetachedFromWindow() {
        shutdown()
        super.onDetachedFromWindow()
    }

    override fun onWindowVisibilityChanged(visibility: Int) {
        super.onWindowVisibilityChanged(visibility)
        if (visibility != VISIBLE) disarm() else post { arm() }
    }

    override fun onVisibilityChanged(changedView: View, visibility: Int) {
        super.onVisibilityChanged(changedView, visibility)
        if (visibility != VISIBLE) disarm()
    }

    private fun arm() {
        if (!wantArmed || armed || width <= 0 || height <= 0 || !isShown) return
        try {
            val h = helper ?: TouchHelper.create(this, TouchHelper.FEATURE_SF_TOUCH_RENDER, rawCallback)
                .also { helper = it }
            try { h.enableSideBtnErase(false) } catch (e: Throwable) {}
            h.enableFingerTouch(false)
            h.setPenUpRefreshEnabled(false)
            try { h.setFilterRepeatMovePoint(true) } catch (e: Throwable) {}
            applyConfig(h)
            if (!h.isRawDrawingCreated()) h.openRawDrawing()
            applyConfig(h) // open resets style
            h.setRawDrawingEnabled(true)
            armed = h.isRawDrawingCreated() && h.isRawDrawingInputEnabled() &&
                h.isRawDrawingRenderEnabled()
            if (armed) armCount++
            // No scribble/DU mode: on a partial-screen canvas it froze the
            // rest of the window (controls invisible, finger taps dead).
            // Raw drawing alone still gives native pen latency.
            reportDiag(if (armed) "armed" else "FAILED")
            // Arming can leave the area above the canvas stale/blank on
            // e-ink; force a quality refresh of the whole window.
            postDelayed({ rootView?.let { refreshEink(it) } }, 350)
        } catch (e: Throwable) {
            armed = false
            reportDiag("error: ${e.javaClass.simpleName} ${e.message}")
        }
    }

    private fun applyConfig(h: TouchHelper) {
        // Limit rect is view-relative (Onyx demo contract), not screen coords.
        h.setLimitRect(Rect(0, 0, width, height), ArrayList())
        h.setStrokeWidth((width * penWidth).coerceAtLeast(1f))
        h.setStrokeColor(penColor)
        // Fountain style renders live pressure variation in firmware;
        // pencil style is fixed-width until the stroke commits.
        h.setStrokeStyle(TouchHelper.STROKE_STYLE_FOUNTAIN)
    }

    private fun disarm() {
        armed = false
        try { helper?.setRawDrawingEnabled(false) } catch (e: Throwable) {}
        if (scribbleOn) {
            try { EpdController.leaveScribbleMode(this) } catch (e: Throwable) {}
            scribbleOn = false
        }
        try { EpdController.resetViewUpdateMode(this) } catch (e: Throwable) {}
    }

    private fun shutdown() {
        disarm()
        try { helper?.closeRawDrawing() } catch (e: Throwable) {}
        helper = null
    }

    private fun reportDiag(state: String) {
        mainHandler.post {
            onDiag?.invoke("Boox raw ink: $state, strokes=$strokesCommitted, hover=$hoverEvents, arms=$armCount, canvas=${width}x$height")
        }
    }

    private val rawCallback = object : RawInputCallback() {
        override fun onBeginRawDrawing(shortcut: Boolean, point: TouchPoint) {
            synchronized(rawPoints) { rawPoints.clear(); seen.clear(); lastTs = Long.MIN_VALUE; accept(point) }
        }

        override fun onEndRawDrawing(shortcut: Boolean, point: TouchPoint) {
            val pts: List<TouchPoint>
            synchronized(rawPoints) { accept(point); pts = ArrayList(rawPoints); rawPoints.clear() }
            mainHandler.post { emitStroke(pts) }
        }

        override fun onRawDrawingTouchPointMoveReceived(point: TouchPoint) {
            synchronized(rawPoints) { accept(point) }
        }

        override fun onRawDrawingTouchPointListReceived(list: TouchPointList) {
            synchronized(rawPoints) { for (p in list.points) accept(p) }
        }

        override fun onBeginRawErasing(shortcut: Boolean, point: TouchPoint) {
            synchronized(erasePoints) { erasePoints.clear(); erasePoints.add(point) }
        }

        override fun onEndRawErasing(shortcut: Boolean, point: TouchPoint) {
            val pts: List<TouchPoint>
            synchronized(erasePoints) { erasePoints.add(point); pts = ArrayList(erasePoints); erasePoints.clear() }
            mainHandler.post { emitErase(pts) }
        }

        override fun onRawErasingTouchPointMoveReceived(point: TouchPoint) {
            synchronized(erasePoints) { erasePoints.add(point) }
        }

        override fun onRawErasingTouchPointListReceived(list: TouchPointList) {
            synchronized(erasePoints) { erasePoints.addAll(list.points) }
        }
    }

    private fun accept(p: TouchPoint) {
        val key = p.timestamp * 1000003L xor (p.x.toRawBits().toLong() shl 32) xor
            (p.y.toRawBits().toLong() and 0xffffffffL)
        if (p.timestamp < lastTs || key in seen) return
        seen.add(key)
        lastTs = p.timestamp
        rawPoints.add(p)
    }

    private fun normalize(points: List<TouchPoint>): List<Float> {
        val w = width.toFloat()
        if (w <= 0f) return emptyList()
        val maxY = 1f / ink.aspect
        val out = ArrayList<Float>(points.size * 2)
        for (p in points) {
            val x = (p.x / w).coerceIn(0f, 1f)
            val y = (p.y / w).coerceIn(0f, maxY)
            // Thin points the same way the Compose canvas does.
            if (out.size >= 2) {
                val dx = x - out[out.size - 2]
                val dy = y - out[out.size - 1]
                if (dx * dx + dy * dy < 0.000004f && p !== points.last()) continue
            }
            out += x; out += y
        }
        return out
    }

    private fun emitStroke(points: List<TouchPoint>) {
        val flat = normalize(points)
        if (flat.isEmpty()) return
        val maxPressure = try {
            val m = EpdController.getMaxTouchPressure(); if (m > 0f) m else 4096f
        } catch (e: Throwable) { 4096f }
        // normalize() thins points; pressure list must match kept points.
        val kept = keptPoints(points)
        val pressures = kept.map { (it.pressure / maxPressure).coerceIn(0f, 1f) }
        strokesCommitted++
        onStroke?.invoke(InkStroke(flat, pressures, penWidth, penColor))
        reportDiag("armed")
    }

    /** Points surviving the same thinning normalize() applies. */
    private fun keptPoints(points: List<TouchPoint>): List<TouchPoint> {
        val w = width.toFloat()
        if (w <= 0f) return emptyList()
        val maxY = 1f / ink.aspect
        val kept = ArrayList<TouchPoint>()
        var lastX = 0f; var lastY = 0f
        for (p in points) {
            val x = (p.x / w).coerceIn(0f, 1f)
            val y = (p.y / w).coerceIn(0f, maxY)
            if (kept.isNotEmpty()) {
                val dx = x - lastX; val dy = y - lastY
                if (dx * dx + dy * dy < 0.000004f && p !== points.last()) continue
            }
            kept.add(p); lastX = x; lastY = y
        }
        return kept
    }

    private fun emitErase(points: List<TouchPoint>) {
        val flat = normalize(points)
        if (flat.isNotEmpty()) onErase?.invoke(flat)
    }
}
