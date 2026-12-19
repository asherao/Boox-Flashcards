package app.handwritingflashcards.core

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/**
 * One pen stroke: flat list x0,y0,x1,y1,... Units are fractions of the card
 * width (resolution independent). [pr] is normalized pressure 0..1 per point
 * (empty for strokes written before v0.4.0), [w] base width as a fraction of
 * card width, [c] ARGB color.
 */
@Serializable
data class InkStroke(
    val p: List<Float>,
    val pr: List<Float> = emptyList(),
    val w: Float = 0.005f,
    val c: Int = 0xFF000000.toInt(),
) {
    /**
     * Render width for point [i]: pressure shapes the line, mapped between
     * the user's calibrated light/hard limits.
     */
    fun widthAt(i: Int, light: Float = 0.1f, hard: Float = 0.9f): Float {
        val pressure = pr.getOrNull(i) ?: return w
        val span = (hard - light).coerceAtLeast(0.05f)
        val t = ((pressure - light) / span).coerceIn(0f, 1f)
        return w * (0.45f + 1.1f * t)
    }
}

/**
 * A handwritten card side. [aspect] is width / height. [bg] is the paper
 * template (0 none, 1 lines, 2 grid, 3 dots), [bgSize] its spacing
 * (0 small, 1 medium, 2 large).
 */
@Serializable
data class Ink(
    val aspect: Float = 1.5f,
    val strokes: List<InkStroke> = emptyList(),
    val bg: Int = 0,
    val bgSize: Int = 1,
) {
    val isEmpty: Boolean get() = strokes.isEmpty()
    fun undo(): Ink = copy(strokes = strokes.dropLast(1))
    fun clear(): Ink = copy(strokes = emptyList())
}

val AppJson = Json {
    ignoreUnknownKeys = true
    encodeDefaults = true
}

fun Ink.toJson(): String = AppJson.encodeToString(Ink.serializer(), this)

/** Lenient: corrupt data becomes a blank side instead of crashing the UI. */
fun String.toInk(): Ink = runCatching { AppJson.decodeFromString(Ink.serializer(), this) }.getOrDefault(Ink())
