package app.handwritingflashcards.data

import androidx.room.withTransaction
import app.handwritingflashcards.core.CardDto
import app.handwritingflashcards.core.DeckDto
import app.handwritingflashcards.core.DeckFile
import app.handwritingflashcards.core.toInk
import app.handwritingflashcards.core.toJson
import java.util.UUID

data class ImportResult(val added: Int, val updated: Int, val unchanged: Int)

class Repository(private val db: AppDatabase) {
    private val dao = db.dao()

    fun observeDecks(today: Long) = dao.observeDecks(today)
    fun observeCards(deckId: String) = dao.observeCards(deckId)
    suspend fun dueCards(deckId: String, today: Long, limit: Int) = dao.dueCards(deckId, today, limit)
    suspend fun card(id: String) = dao.card(id)
    suspend fun saveCard(card: CardEntity) = dao.upsertCard(card)
    suspend fun deleteCard(id: String) = dao.deleteCard(id)
    suspend fun deleteDeck(id: String) = dao.deleteDeck(id)

    suspend fun createDeck(name: String) =
        dao.insertDeckIfMissing(DeckEntity(UUID.randomUUID().toString(), name, System.currentTimeMillis()))

    suspend fun export(): DeckFile {
        val cards = dao.allCards().groupBy { it.deckId }
        val decks = dao.allDecks().map { d ->
            DeckDto(d.id, d.name, d.createdAt, cards[d.id].orEmpty().map { it.toDto() })
        }
        return DeckFile(exportedAt = System.currentTimeMillis(), decks = decks)
    }

    /** Merge by id; a card is overwritten only if the incoming copy has a newer updatedAt. */
    suspend fun import(file: DeckFile): ImportResult {
        require(file.format == DeckFile.FORMAT) { "This is not a Handwriting Flashcards file." }
        require(file.version <= DeckFile.VERSION) { "This file comes from a newer version of the app. Please update." }
        var added = 0; var updated = 0; var unchanged = 0
        db.withTransaction {
            for (d in file.decks) {
                dao.insertDeckIfMissing(DeckEntity(d.id, d.name, d.createdAt))
                for (c in d.cards) {
                    val existing = dao.card(c.id)
                    if (existing == null || c.updatedAt > existing.updatedAt) {
                        dao.upsertCard(c.toEntity(d.id))
                        if (existing == null) added++ else updated++
                    } else unchanged++
                }
            }
        }
        return ImportResult(added, updated, unchanged)
    }
}

private fun CardEntity.toDto() = CardDto(id, front.toInk(), back.toInk(), createdAt, updatedAt, dueDay, intervalDays, ease, reps, lapses)

private fun CardDto.toEntity(deckId: String) =
    CardEntity(id, deckId, front.toJson(), back.toJson(), createdAt, updatedAt, dueDay, intervalDays, ease, reps, lapses)
