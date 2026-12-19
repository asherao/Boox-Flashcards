package app.handwritingflashcards.core

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/** One pen stroke: flat list x0,y0,x1,y1,... Units are fractions of the card width (resolution independent). */
@Serializable
data class InkStroke(val p: List<Float>)

/** A handwritten card side. [aspect] is width / height. */
@Serializable
data class Ink(val aspect: Float = 1.5f, val strokes: List<InkStroke> = emptyList()) {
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
