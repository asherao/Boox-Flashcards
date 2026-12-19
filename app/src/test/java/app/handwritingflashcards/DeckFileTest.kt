package app.handwritingflashcards

import app.handwritingflashcards.core.CardDto
import app.handwritingflashcards.core.DeckDto
import app.handwritingflashcards.core.DeckFile
import app.handwritingflashcards.core.Ink
import app.handwritingflashcards.core.InkStroke
import org.junit.Assert.assertThrows
import org.junit.Test

class DeckFileTest {
    private fun card(id: String = "card-1", aspect: Float = 1.5f, ease: Double = 2.5) = CardDto(
        id = id,
        front = Ink(aspect, listOf(InkStroke(listOf(0.1f, 0.1f, 0.2f, 0.2f)))),
        back = Ink(aspect, listOf(InkStroke(listOf(0.1f, 0.1f, 0.2f, 0.2f)))),
        createdAt = 1, updatedAt = 1, dueDay = 1, intervalDays = 1,
        ease = ease, reps = 1, lapses = 0,
    )

    private fun file(cards: List<CardDto> = listOf(card()), version: Int = 1) = DeckFile(
        version = version, exportedAt = 1,
        decks = listOf(DeckDto("deck-1", "Example deck", 1, cards)),
    )

    @Test fun validFilePasses() { file().validate() }

    @Test fun rejectsNewerVersion() {
        assertThrows(IllegalArgumentException::class.java) { file(version = 99).validate() }
    }

    @Test fun rejectsDuplicateCardIds() {
        assertThrows(IllegalArgumentException::class.java) { file(listOf(card(), card())).validate() }
    }

    @Test fun rejectsBadAspectAndEase() {
        assertThrows(IllegalArgumentException::class.java) { file(listOf(card(aspect = 0f))).validate() }
        assertThrows(IllegalArgumentException::class.java) { file(listOf(card(ease = 9.0))).validate() }
    }
}
