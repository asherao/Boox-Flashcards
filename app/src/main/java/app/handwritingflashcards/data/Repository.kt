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
        dao.insertDeckIfMissing(DeckEntity(UUID.randomUUID().toString(), name.trim(), System.currentTimeMillis()))

    suspend fun renameDeck(id: String, name: String) = dao.renameDeck(id, name.trim())
    suspend fun deck(id: String) = dao.deck(id)
    suspend fun setDeckTemplate(id: String, bg: Int, bgSize: Int) = dao.setDeckTemplate(id, bg, bgSize)

    /** Copy a deck and its cards; copies start fresh (SRS reset). Returns new deck id. */
    suspend fun duplicateDeck(deckId: String, today: Long): String? {
        val source = dao.allDecks().firstOrNull { it.id == deckId } ?: return null
        val now = System.currentTimeMillis()
        val newId = UUID.randomUUID().toString()
        db.withTransaction {
            dao.insertDeckIfMissing(DeckEntity(newId, source.name + " copy", now, source.bg, source.bgSize))
            for (c in dao.allCards().filter { it.deckId == deckId }) {
                dao.upsertCard(
                    c.copy(
                        id = UUID.randomUUID().toString(), deckId = newId,
                        createdAt = now, updatedAt = now, dueDay = today,
                        intervalDays = 0, ease = 2.5, reps = 0, lapses = 0,
                    )
                )
            }
        }
        return newId
    }

    suspend fun export(): DeckFile {
        val cards = dao.allCards().groupBy { it.deckId }
        val decks = dao.allDecks().map { d ->
            DeckDto(d.id, d.name, d.createdAt, cards[d.id].orEmpty().map { it.toDto() }, d.bg, d.bgSize)
        }
        return DeckFile(exportedAt = System.currentTimeMillis(), decks = decks)
    }

    /** Merge by id; a card is overwritten only if the incoming copy has a newer updatedAt. */
    suspend fun import(file: DeckFile): ImportResult {
        file.validate()
        var added = 0; var updated = 0; var unchanged = 0
        db.withTransaction {
            for (d in file.decks) {
                dao.insertDeckIfMissing(DeckEntity(d.id, d.name, d.createdAt, d.bg, d.bgSize))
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

private fun CardEntity.toDto() = CardDto(id, front.toInk(), back.toInk(), createdAt, updatedAt, dueDay, intervalDays, ease, reps, lapses, name)

private fun CardDto.toEntity(deckId: String) =
    CardEntity(id, deckId, front.toJson(), back.toJson(), createdAt, updatedAt, dueDay, intervalDays, ease, reps, lapses, name)
