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
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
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
    data object Settings : Screen
    data class Cards(val deckId: String, val deckName: String) : Screen
    data class Edit(val deckId: String, val cardId: String?) : Screen
    data class Study(val deckId: String) : Screen
}

data class StudyState(val queue: List<CardEntity>, val index: Int = 0, val revealed: Boolean = false) {
    val done: Boolean get() = index >= queue.size
}

class MainViewModel(app: Application) : AndroidViewModel(app) {
    private val repo = Repository(AppDatabase.get(app))
    private val prefs = app.getSharedPreferences("settings", android.content.Context.MODE_PRIVATE)

    /** Onyx raw ink in the editor; on by default, Boox-only at runtime. */
    var rawInkEnabled by mutableStateOf(prefs.getBoolean("rawInk", true)); private set
    var booxDiag by mutableStateOf("Boox raw ink: editor not opened yet this session"); private set

    fun updateRawInkEnabled(enabled: Boolean) {
        rawInkEnabled = enabled
        prefs.edit().putBoolean("rawInk", enabled).apply()
    }

    /** Calibrated pen pressure limits, normalized 0..1. */
    var pressureLight by mutableStateOf(prefs.getFloat("pressureLight", 0.1f)); private set
    var pressureHard by mutableStateOf(prefs.getFloat("pressureHard", 0.9f)); private set

    fun updatePressureLight(value: Float) {
        pressureLight = value.coerceIn(0f, 0.95f)
        prefs.edit().putFloat("pressureLight", pressureLight).apply()
    }

    fun updatePressureHard(value: Float) {
        pressureHard = value.coerceIn(0.05f, 1f)
        prefs.edit().putFloat("pressureHard", pressureHard).apply()
    }

    /** Changeable pen width presets (fraction of card width). */
    var penSizeS by mutableStateOf(prefs.getFloat("penSizeS", 0.003f)); private set
    var penSizeM by mutableStateOf(prefs.getFloat("penSizeM", 0.005f)); private set
    var penSizeL by mutableStateOf(prefs.getFloat("penSizeL", 0.0085f)); private set

    fun updatePenSize(which: Int, value: Float) {
        val v = value.coerceIn(0.001f, 0.02f)
        when (which) {
            0 -> { penSizeS = v; prefs.edit().putFloat("penSizeS", v).apply() }
            1 -> { penSizeM = v; prefs.edit().putFloat("penSizeM", v).apply() }
            else -> { penSizeL = v; prefs.edit().putFloat("penSizeL", v).apply() }
        }
    }

    fun updateBooxDiag(diag: String) {
        if (booxDiag != diag) booxDiag = diag
    }
    private val today = MutableStateFlow(epochDay())

    @OptIn(ExperimentalCoroutinesApi::class)
    val decks: StateFlow<List<DeckSummary>> = today
        .flatMapLatest { repo.observeDecks(it) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    var stack by mutableStateOf<List<Screen>>(listOf(Screen.Decks)); private set
    var study by mutableStateOf<StudyState?>(null); private set
    var notice by mutableStateOf<String?>(null); private set
    val screen: Screen get() = stack.last()

    private var studyGeneration = 0
    private var saveInFlight = false

    init {
        // Roll "due" counts over at midnight even if the app stays open.
        viewModelScope.launch {
            while (isActive) {
                delay(60_000)
                refreshToday()
            }
        }
    }

    /** Called on resume so "due" counts roll over at midnight. */
    fun refreshToday() { today.value = epochDay() }

    fun open(s: Screen) { stack = stack + s }

    fun back() {
        if (stack.size > 1) {
            if (screen is Screen.Study) { studyGeneration++; study = null }
            stack = stack.dropLast(1)
        }
    }

    fun dismissNotice() { notice = null }

    // ----- decks & cards -----
    fun createDeck(name: String) {
        if (name.isBlank()) return
        val firstDeck = decks.value.isEmpty()
        viewModelScope.launch { repo.createDeck(name) }
        if (firstDeck) {
            notice = "First deck created. Tip: Export (top right) backs up your decks to a file."
        }
    }

    fun renameDeck(id: String, name: String) {
        if (name.isBlank()) return
        viewModelScope.launch { repo.renameDeck(id, name) }
        // Keep the open Cards screen title in sync.
        stack = stack.map { if (it is Screen.Cards && it.deckId == id) it.copy(deckName = name.trim()) else it }
    }
    fun cards(deckId: String) = repo.observeCards(deckId)
    suspend fun loadCard(id: String) = repo.card(id)
    suspend fun loadDeck(id: String) = repo.deck(id)
    fun setDeckDefaultTemplate(deckId: String, bg: Int, bgSize: Int) {
        viewModelScope.launch {
            repo.setDeckTemplate(deckId, bg, bgSize)
            notice = "Deck default template set."
        }
    }

    fun deleteDeck(id: String) { viewModelScope.launch { repo.deleteDeck(id); back() } }
    fun deleteCard(id: String) { viewModelScope.launch { repo.deleteCard(id); back() } }

    fun saveCard(deckId: String, cardId: String?, front: Ink, back: Ink, name: String = "") {
        if (saveInFlight) return
        saveInFlight = true
        viewModelScope.launch {
            try {
                val now = System.currentTimeMillis()
                val existing = cardId?.let { repo.card(it) }
                if (cardId != null && existing == null) {
                    notice = "That card no longer exists."
                    back()
                    return@launch
                }
                val card = existing?.copy(front = front.toJson(), back = back.toJson(), updatedAt = now, name = name.trim())
                    ?: CardEntity(
                        id = UUID.randomUUID().toString(), deckId = deckId, front = front.toJson(), back = back.toJson(),
                        createdAt = now, updatedAt = now, dueDay = epochDay(), intervalDays = 0, ease = 2.5, reps = 0, lapses = 0, name = name.trim(),
                    )
                repo.saveCard(card)
                back()
            } finally {
                saveInFlight = false
            }
        }
    }

    fun duplicateDeck(deckId: String) {
        viewModelScope.launch {
            notice = if (repo.duplicateDeck(deckId, epochDay()) != null) "Deck duplicated." else "That deck no longer exists."
        }
    }

    /** Copy a card as a fresh new card (SRS reset, due today). */
    fun duplicateCard(card: CardEntity) {
        viewModelScope.launch {
            val now = System.currentTimeMillis()
            repo.saveCard(
                card.copy(
                    id = UUID.randomUUID().toString(),
                    name = if (card.name.isBlank()) "" else card.name + " copy",
                    createdAt = now, updatedAt = now, dueDay = epochDay(),
                    intervalDays = 0, ease = 2.5, reps = 0, lapses = 0,
                )
            )
            notice = "Card duplicated."
        }
    }

    // ----- study -----
    fun startStudy(deckId: String) {
        val generation = ++studyGeneration
        study = null
        open(Screen.Study(deckId))
        viewModelScope.launch {
            val queue = repo.dueCards(deckId, epochDay(), SESSION_LIMIT)
            // Ignore a slow load if the user already left or restarted study.
            if (generation == studyGeneration && screen is Screen.Study) {
                study = StudyState(queue)
            }
        }
    }

    fun reveal() { study = study?.copy(revealed = true) }

    fun rate(rating: Rating) {
        val s = study ?: return
        if (!s.revealed) return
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
                    val stream = resolver.openOutputStream(uri) ?: error("Could not open export file.")
                    stream.use { it.write(json.toByteArray()) }
                }
                "Exported."
            }.getOrElse { "Export failed." }
        }
    }

    fun importFrom(resolver: ContentResolver, uri: Uri) {
        viewModelScope.launch {
            notice = try {
                val text = withContext(Dispatchers.IO) {
                    resolver.openInputStream(uri)?.use { input ->
                        val out = java.io.ByteArrayOutputStream()
                        val buffer = ByteArray(64 * 1024)
                        while (true) {
                            val read = input.read(buffer)
                            if (read < 0) break
                            out.write(buffer, 0, read)
                            require(out.size() <= MAX_IMPORT_BYTES) { "That file is too large to import." }
                        }
                        out.toByteArray().decodeToString()
                    } ?: throw IllegalArgumentException("Could not open that file.")
                }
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

    private companion object {
        const val SESSION_LIMIT = 100
        const val MAX_IMPORT_BYTES = 50 * 1024 * 1024
    }
}
