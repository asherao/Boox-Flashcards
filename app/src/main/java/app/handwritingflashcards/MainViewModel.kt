package app.handwritingflashcards

import android.app.Application
import android.content.ContentResolver
import android.net.Uri
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import app.handwritingflashcards.core.AppJson
import app.handwritingflashcards.core.DeckFile
import app.handwritingflashcards.core.Ink
import app.handwritingflashcards.core.Rating
import app.handwritingflashcards.core.Scheduler
import app.handwritingflashcards.core.epochDay
import app.handwritingflashcards.core.toJson
import app.handwritingflashcards.data.AppDatabase
import app.handwritingflashcards.data.CardEntity
import app.handwritingflashcards.data.DeckSummary
import app.handwritingflashcards.data.Repository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerializationException
import java.util.UUID

sealed interface Screen {
    data object Decks : Screen
    data class Cards(val deckId: String, val deckName: String) : Screen
    data class Edit(val deckId: String, val cardId: String?) : Screen
    data class Study(val deckId: String) : Screen
}

data class StudyState(val queue: List<CardEntity>, val index: Int = 0, val revealed: Boolean = false) {
    val done: Boolean get() = index >= queue.size
}

class MainViewModel(app: Application) : AndroidViewModel(app) {
    private val repo = Repository(AppDatabase.get(app))
    private val today = MutableStateFlow(epochDay())

    @OptIn(ExperimentalCoroutinesApi::class)
    val decks: StateFlow<List<DeckSummary>> = today
        .flatMapLatest { repo.observeDecks(it) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    var stack by mutableStateOf<List<Screen>>(listOf(Screen.Decks)); private set
    var study by mutableStateOf<StudyState?>(null); private set
    var notice by mutableStateOf<String?>(null); private set
    val screen: Screen get() = stack.last()

    /** Called on resume so "due" counts roll over at midnight. */
    fun refreshToday() { today.value = epochDay() }

    fun open(s: Screen) { stack = stack + s }

    fun back() {
        if (stack.size > 1) {
            if (screen is Screen.Study) study = null
            stack = stack.dropLast(1)
        }
    }

    fun dismissNotice() { notice = null }

    // ----- decks & cards -----
    fun createDeck(name: String) { viewModelScope.launch { repo.createDeck(name) } }
    fun cards(deckId: String) = repo.observeCards(deckId)
    suspend fun loadCard(id: String) = repo.card(id)

    fun deleteDeck(id: String) { viewModelScope.launch { repo.deleteDeck(id); back() } }
    fun deleteCard(id: String) { viewModelScope.launch { repo.deleteCard(id); back() } }

    fun saveCard(deckId: String, cardId: String?, front: Ink, back: Ink) {
        viewModelScope.launch {
            val now = System.currentTimeMillis()
            val existing = cardId?.let { repo.card(it) }
            val card = existing?.copy(front = front.toJson(), back = back.toJson(), updatedAt = now)
                ?: CardEntity(
                    id = UUID.randomUUID().toString(), deckId = deckId, front = front.toJson(), back = back.toJson(),
                    createdAt = now, updatedAt = now, dueDay = epochDay(), intervalDays = 0, ease = 2.5, reps = 0, lapses = 0,
                )
            repo.saveCard(card)
            back()
        }
    }

    // ----- study -----
    fun startStudy(deckId: String) {
        open(Screen.Study(deckId))
        viewModelScope.launch { study = StudyState(repo.dueCards(deckId, epochDay(), SESSION_LIMIT)) }
    }

    fun reveal() { study = study?.copy(revealed = true) }

    fun rate(rating: Rating) {
        val s = study ?: return
        val card = s.queue.getOrNull(s.index) ?: return
        val n = Scheduler.next(card.srs(), rating)
        val updated = card.copy(
            dueDay = epochDay() + n.intervalDays, intervalDays = n.intervalDays,
            ease = n.ease, reps = n.reps, lapses = n.lapses, updatedAt = System.currentTimeMillis(),
        )
        study = s.copy(index = s.index + 1, revealed = false)
        viewModelScope.launch { repo.saveCard(updated) }
    }

    // ----- import / export -----
    fun exportTo(resolver: ContentResolver, uri: Uri) {
        viewModelScope.launch {
            notice = runCatching {
                withContext(Dispatchers.IO) {
                    val json = AppJson.encodeToString(DeckFile.serializer(), repo.export())
                    resolver.openOutputStream(uri)!!.use { it.write(json.toByteArray()) }
                }
                "Exported."
            }.getOrElse { "Export failed." }
        }
    }

    fun importFrom(resolver: ContentResolver, uri: Uri) {
        viewModelScope.launch {
            notice = try {
                val text = withContext(Dispatchers.IO) { resolver.openInputStream(uri)!!.use { it.readBytes().decodeToString() } }
                val r = repo.import(AppJson.decodeFromString(DeckFile.serializer(), text))
                "Imported: ${r.added} new, ${r.updated} updated, ${r.unchanged} unchanged."
            } catch (e: SerializationException) {
                "That file is not a valid deck file."
            } catch (e: IllegalArgumentException) {
                e.message ?: "Import failed."
            } catch (e: Exception) {
                "Import failed."
            }
        }
    }

    private companion object { const val SESSION_LIMIT = 100 }
}
