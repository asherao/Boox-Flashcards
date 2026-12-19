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
        const val VERSION = 2
        const val MAX_DECKS = 1000
        const val MAX_CARDS = 100_000
        const val MAX_STROKES_PER_SIDE = 5000
        const val MAX_POINTS_PER_STROKE = 20_000
    }

    /**
     * Reject files that would crash the UI or corrupt scheduler state.
     * Throws IllegalArgumentException with a user-readable message.
     */
    fun validate() {
        require(format == FORMAT) { "This is not a Handwriting Flashcards file." }
        require(version in 1..VERSION) {
            if (version > VERSION) "This file comes from a newer version of the app. Please update."
            else "That file is not a valid deck file."
        }
        require(decks.size <= MAX_DECKS) { "That file has too many decks." }
        require(decks.sumOf { it.cards.size } <= MAX_CARDS) { "That file has too many cards." }
        val deckIds = HashSet<String>()
        val cardIds = HashSet<String>()
        for (deck in decks) {
            require(deck.id.isNotBlank() && deckIds.add(deck.id)) { "That file has a missing or duplicate deck id." }
            require(deck.name.isNotBlank()) { "That file has a deck with no name." }
            for (card in deck.cards) {
                require(card.id.isNotBlank() && cardIds.add(card.id)) { "That file has a missing or duplicate card id." }
                require(card.intervalDays in 0..Scheduler.MAX_INTERVAL_DAYS) { "That file has an invalid card interval." }
                require(card.ease.isFinite() && card.ease in Scheduler.MIN_EASE..Scheduler.MAX_EASE) {
                    "That file has an invalid card ease."
                }
                require(card.reps >= 0 && card.lapses >= 0) { "That file has invalid card counts." }
                require(card.name.length <= 200) { "That file has a card name that is too long." }
                card.front.validateSide()
                card.back.validateSide()
            }
        }
    }
}

private fun Ink.validateSide() {
    require(aspect.isFinite() && aspect in 0.2f..5f) { "That file has an invalid card size." }
    require(bg in 0..3 && bgSize in 0..2) { "That file has an invalid card template." }
    require(strokes.size <= DeckFile.MAX_STROKES_PER_SIDE) { "That file has a card with too many strokes." }
    for (stroke in strokes) {
        require(stroke.p.size in 2..DeckFile.MAX_POINTS_PER_STROKE && stroke.p.size % 2 == 0) {
            "That file has an invalid stroke."
        }
        require(stroke.p.all { it.isFinite() && it in -0.5f..1.5f }) { "That file has an invalid stroke." }
        require(stroke.pr.isEmpty() || stroke.pr.size == stroke.p.size / 2) { "That file has an invalid stroke." }
        require(stroke.pr.all { it.isFinite() && it in 0f..1f }) { "That file has an invalid stroke." }
        require(stroke.w.isFinite() && stroke.w in 0.0005f..0.05f) { "That file has an invalid stroke." }
    }
}

@Serializable
data class DeckDto(
    val id: String,
    val name: String,
    val createdAt: Long,
    val cards: List<CardDto> = emptyList(),
    val bg: Int = 0,
    val bgSize: Int = 1,
)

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
    val name: String = "",
)
