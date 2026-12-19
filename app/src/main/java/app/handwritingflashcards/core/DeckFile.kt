package app.handwritingflashcards.core

import kotlinx.serialization.Serializable

/**
 * Interchange / backup format. Spec: docs/DECK_FORMAT.md.
 * Any companion app reads and writes this; nothing else is needed to sync.
 */
@Serializable
data class DeckFile(
    val format: String = FORMAT,
    val version: Int = VERSION,
    val exportedAt: Long,
    val decks: List<DeckDto>,
) {
    companion object {
        const val FORMAT = "handwriting-flashcards"
        const val VERSION = 1
    }
}

@Serializable
data class DeckDto(val id: String, val name: String, val createdAt: Long, val cards: List<CardDto> = emptyList())

@Serializable
data class CardDto(
    val id: String,
    val front: Ink,
    val back: Ink,
    val createdAt: Long,
    val updatedAt: Long,
    val dueDay: Long,
    val intervalDays: Int,
    val ease: Double,
    val reps: Int,
    val lapses: Int,
)
