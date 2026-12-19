package app.handwritingflashcards.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.zIndex
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.handwritingflashcards.MainViewModel
import app.handwritingflashcards.Screen
import app.handwritingflashcards.StudyState
import app.handwritingflashcards.core.Ink
import app.handwritingflashcards.core.Rating
import app.handwritingflashcards.core.Scheduler
import app.handwritingflashcards.core.epochDay
import app.handwritingflashcards.core.toInk
import app.handwritingflashcards.data.CardEntity
import app.handwritingflashcards.data.DeckSummary

@Composable
fun App(vm: MainViewModel, onExport: () -> Unit, onImport: () -> Unit) {
    val decks by vm.decks.collectAsStateWithLifecycle()
    BackHandler(enabled = vm.stack.size > 1) { vm.back() }

    Column(Modifier.fillMaxSize().background(Eink.White).safeDrawingPadding()) {
        Box(Modifier.weight(1f)) {
            when (val s = vm.screen) {
                Screen.Decks -> DecksScreen(
                    decks, vm::createDeck,
                    onStudy = { vm.startStudy(it.id) },
                    onCards = { vm.open(Screen.Cards(it.id, it.name)) },
                    onExport = onExport, onImport = onImport,
                    onSettings = { vm.open(Screen.Settings) },
                )
                Screen.Settings -> SettingsScreen(
                    rawInkEnabled = vm.rawInkEnabled,
                    onRawInkChange = vm::updateRawInkEnabled,
                    diag = vm.booxDiag,
                    pressureLight = vm.pressureLight,
                    pressureHard = vm.pressureHard,
                    onPressureLight = vm::updatePressureLight,
                    onPressureHard = vm::updatePressureHard,
                    onBack = vm::back,
                )
                is Screen.Cards -> {
                    val cards by remember(s.deckId) { vm.cards(s.deckId) }.collectAsStateWithLifecycle(initialValue = emptyList())
                    CardsScreen(
                        s.deckName, cards, vm::back,
                        onAdd = { vm.open(Screen.Edit(s.deckId, null)) },
                        onEdit = { vm.open(Screen.Edit(s.deckId, it.id)) },
                        onRenameDeck = { vm.renameDeck(s.deckId, it) },
                        onDeleteDeck = { vm.deleteDeck(s.deckId) },
                    )
                }
                is Screen.Edit -> {
                    var card by remember(s) { mutableStateOf<CardEntity?>(null) }
                    var ready by remember(s) { mutableStateOf(s.cardId == null) }
                    LaunchedEffect(s) { if (s.cardId != null) { card = vm.loadCard(s.cardId); ready = true } }
                    if (ready) EditScreen(
                        card, vm::back,
                        onSave = { f, b -> vm.saveCard(s.deckId, s.cardId, f, b) },
                        onDelete = { s.cardId?.let(vm::deleteCard) },
                        rawInkEnabled = vm.rawInkEnabled,
                        onBooxDiag = vm::updateBooxDiag,
                        pressureLight = vm.pressureLight,
                        pressureHard = vm.pressureHard,
                    )
                }
                is Screen.Study -> StudyScreen(vm.study, vm::back, vm::reveal, vm::rate)
            }
        }
        vm.notice?.let { NoticeBar(it, vm::dismissNotice) }
    }
}

@Composable
private fun NoticeBar(text: String, onDismiss: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().background(Eink.Black).padding(12.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        EText(text, Modifier.weight(1f), color = Eink.White)
        EButton("OK", onDismiss)
    }
}

@Composable
fun DecksScreen(
    decks: List<DeckSummary>,
    onCreate: (String) -> Unit,
    onStudy: (DeckSummary) -> Unit,
    onCards: (DeckSummary) -> Unit,
    onExport: () -> Unit,
    onImport: () -> Unit,
    onSettings: () -> Unit,
) {
    var name by remember { mutableStateOf("") }
    Column(Modifier.fillMaxSize().padding(16.dp)) {
        TopBar("Flashcards") {
            EButton("Import", onImport)
            EButton("Export", onExport)
            EButton("Settings", onSettings)
        }
        Spacer(Modifier.height(12.dp))
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            EField(name, { name = it }, "New deck name", Modifier.weight(1f))
            EButton("Add", { onCreate(name.trim()); name = "" }, enabled = name.isNotBlank())
        }
        Spacer(Modifier.height(12.dp))
        if (decks.isEmpty()) EText("No decks yet. Create one above, or import a file.")
        BoxWithConstraints(Modifier.weight(1f)) {
        val pageSize = maxOf(1, ((maxHeight.value - 72) / 92).toInt())
        Paged(decks, pageSize = pageSize, modifier = Modifier.fillMaxSize()) { d ->
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Column(Modifier.weight(1f)) {
                    EText(d.name, size = 20.sp, bold = true)
                    EText("${d.due} due · ${d.total} cards")
                }
                EButton("Study", { onStudy(d) }, filled = true, enabled = d.due > 0)
                EButton("Cards", { onCards(d) })
            }
        }
        }
    }
}

@Composable
fun SettingsScreen(
    rawInkEnabled: Boolean,
    onRawInkChange: (Boolean) -> Unit,
    diag: String,
    pressureLight: Float,
    pressureHard: Float,
    onPressureLight: (Float) -> Unit,
    onPressureHard: (Float) -> Unit,
    onBack: () -> Unit,
) {
    Column(
        Modifier.fillMaxSize().padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        TopBar("Settings", onBack)
        EText("Boox raw ink", size = 20.sp, bold = true)
        EText(
            "Uses the Onyx pen path in the card editor for native low-latency ink. " +
                "Boox devices only; other devices always use the standard canvas. " +
                "If raw ink fails to start, the editor falls back automatically.",
        )
        EButton(
            "Raw ink: ${if (rawInkEnabled) "on" else "off"}",
            { onRawInkChange(!rawInkEnabled) },
            filled = rawInkEnabled,
        )
        EText("Device: ${if (isOnyxDevice()) "Boox detected" else "not a Boox device"}")
        EText(diag)
        EText("Pressure calibration", size = 20.sp, bold = true)
        EText(
            "Press each pad with the pen: Light with your lightest writing pressure, " +
                "Hard with your firmest. Stroke width maps between your limits.",
        )
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            PressurePad("Light press", pressureLight, Modifier.weight(1f), onPressureLight)
            PressurePad("Hard press", pressureHard, Modifier.weight(1f), onPressureHard)
        }
        Spacer(Modifier.weight(1f))
        EText("Version 0.4.0")
    }
}

@Composable
private fun PressurePad(label: String, value: Float, modifier: Modifier, onCapture: (Float) -> Unit) {
    Box(
        modifier
            .height(96.dp)
            .border(2.dp, Eink.Black)
            .pointerInput(Unit) {
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    var peak = down.pressure
                    down.consume()
                    while (true) {
                        val change = awaitPointerEvent().changes.firstOrNull { it.id == down.id } ?: break
                        if (change.pressure > peak) peak = change.pressure
                        change.consume()
                        if (!change.pressed) break
                    }
                    onCapture(peak.coerceIn(0f, 1f))
                }
            },
        contentAlignment = Alignment.Center,
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            EText(label, bold = true)
            EText("${(value * 100).toInt()}%")
        }
    }
}

@Composable
fun CardsScreen(
    deckName: String,
    cards: List<CardEntity>,
    onBack: () -> Unit,
    onAdd: () -> Unit,
    onEdit: (CardEntity) -> Unit,
    onRenameDeck: (String) -> Unit,
    onDeleteDeck: () -> Unit,
) {
    var armed by remember { mutableStateOf(false) }
    var rename by remember(deckName) { mutableStateOf(deckName) }
    val today = epochDay()
    Column(Modifier.fillMaxSize().padding(16.dp)) {
        TopBar(deckName, onBack) { EButton("New card", onAdd, filled = true) }
        Spacer(Modifier.height(12.dp))
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            EField(rename, { rename = it }, "Deck name", Modifier.weight(1f))
            EButton(
                "Rename",
                { onRenameDeck(rename.trim()) },
                enabled = rename.isNotBlank() && rename.trim() != deckName,
            )
        }
        if (cards.isEmpty()) EText("No cards yet.", Modifier.padding(vertical = 12.dp))
        BoxWithConstraints(Modifier.weight(1f)) {
        val pageSize = maxOf(1, ((maxHeight.value - 72) / 124).toInt())
        Paged(cards, pageSize = pageSize, modifier = Modifier.fillMaxSize()) { c ->
            var flipped by remember(c.id) { mutableStateOf(false) }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.tap { flipped = !flipped }) {
                    InkCanvas(
                        remember(c.front, c.back, flipped) { (if (flipped) c.back else c.front).toInk() },
                        Modifier.width(144.dp),
                    )
                }
                val d = c.dueDay - today
                EText(
                    (if (flipped) "Back · " else "Front · ") + when {
                        d <= 0 -> "Due now"
                        d == 1L -> "Due tomorrow"
                        else -> "Due in $d days"
                    },
                    Modifier.weight(1f),
                )
                EButton("Edit", { onEdit(c) })
            }
        }
        }
        EButton(
            if (armed) "Tap again to delete this deck" else "Delete deck",
            { if (armed) onDeleteDeck() else armed = true },
            Modifier.fillMaxWidth(),
        )
    }
}

@Composable
fun EditScreen(
    initial: CardEntity?,
    onBack: () -> Unit,
    onSave: (Ink, Ink) -> Unit,
    onDelete: () -> Unit,
    rawInkEnabled: Boolean = true,
    onBooxDiag: (String) -> Unit = {},
    pressureLight: Float = 0.1f,
    pressureHard: Float = 0.9f,
) {
    var front by remember { mutableStateOf(initial?.front?.toInk() ?: Ink()) }
    var back by remember { mutableStateOf(initial?.back?.toInk() ?: Ink()) }
    var side by remember { mutableIntStateOf(0) }
    var finger by remember { mutableStateOf(false) }
    var armed by remember { mutableStateOf(false) }
    var clearArmed by remember { mutableStateOf(false) }
    var discardArmed by remember { mutableStateOf(false) }
    var saving by remember { mutableStateOf(false) }
    var rawFailed by remember { mutableStateOf(false) }
    var writing by remember { mutableStateOf(false) }
    var hoverArmed by remember { mutableStateOf(false) }
    var penWidth by remember { mutableStateOf(0.005f) }
    var penColor by remember { mutableStateOf(0xFF000000.toInt()) }
    val useRawInk = rawInkEnabled && !rawFailed && isOnyxDevice()
    val current = if (side == 0) front else back
    fun update(i: Ink) { if (side == 0) front = i else back = i; clearArmed = false; discardArmed = false }
    val dirty = front != (initial?.front?.toInk() ?: Ink()) || back != (initial?.back?.toInk() ?: Ink())
    fun guardedBack() {
        if (dirty && !discardArmed) discardArmed = true else onBack()
    }
    BackHandler { if (writing) writing = false else guardedBack() }

    Column(Modifier.fillMaxSize().padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        // Controls draw above the canvas layer: the raw-ink surface blanks
        // anything drawn before it, wherever it sits on screen.
        Column(Modifier.zIndex(1f), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            TopBar(if (initial == null) "New card" else "Edit card", ::guardedBack) {
                if (initial != null) EButton(if (armed) "Confirm" else "Delete", { if (armed) onDelete() else armed = true })
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                EButton("Front", { side = 0 }, Modifier.weight(1f), filled = side == 0)
                EButton("Back", { side = 1 }, Modifier.weight(1f), filled = side == 1)
            }
        }
        BoxWithConstraints(Modifier.fillMaxWidth().weight(1f)) {
            val canvasWidth = minOf(maxWidth, maxHeight * current.aspect)
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                if (useRawInk) {
                    BooxInkCanvas(
                        current,
                        Modifier.width(canvasWidth),
                        armed = writing || hoverArmed,
                        penWidth = penWidth,
                        penColor = penColor,
                        pressureLight = pressureLight,
                        pressureHard = pressureHard,
                        onInkChange = { update(it) },
                        onDiag = { diag ->
                            onBooxDiag(diag)
                            if ("FAILED" in diag || "error" in diag) rawFailed = true
                        },
                        onUndoGesture = { update(current.undo()) },
                        onHover = { inside -> hoverArmed = inside },
                    )
                } else {
                    InkCanvas(current, Modifier.width(canvasWidth), editable = true, allowTouch = finger, penWidth = penWidth, penColor = penColor, pressureLight = pressureLight, pressureHard = pressureHard, onInkChange = { update(it) })
                }
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            EText("Pen:")
            listOf("S" to 0.003f, "M" to 0.005f, "L" to 0.0085f).forEach { (label, w) ->
                EButton(label, { penWidth = w }, filled = penWidth == w)
            }
            listOf(
                "Black" to 0xFF000000.toInt(),
                "Blue" to 0xFF1D4ED8.toInt(),
                "Red" to 0xFFB91C1C.toInt(),
                "Green" to 0xFF15803D.toInt(),
            ).forEach { (label, c) ->
                EButton(label, { penColor = c }, filled = penColor == c)
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            EButton("Undo", { update(current.undo()) }, enabled = !current.isEmpty)
            EButton(
                if (clearArmed) "Tap again to clear" else "Clear",
                { if (clearArmed) update(current.clear()) else clearArmed = true },
                enabled = !current.isEmpty,
            )
            EButton("Finger: ${if (finger) "on" else "off"}", { finger = !finger })
            if (useRawInk) EButton(
                if (writing) "Done writing" else "Write",
                { writing = !writing },
                filled = writing,
            )
        }
        EText(
            when {
                discardArmed -> "Unsaved ink. Tap Back again to discard it."
                useRawInk && (writing || hoverArmed) -> "Writing mode: pen draws, stylus end erases, two-finger tap undoes. Done writing or Back for controls."
                useRawInk -> "Hover the pen over the card to write, or tap Write. Both sides need some ink."
                else -> "Write with the stylus, erase with the stylus end. Both sides need some ink."
            },
        )
        EButton(
            if (saving) "Saving…" else "Save",
            { saving = true; onSave(front, back) },
            Modifier.fillMaxWidth(),
            filled = true,
            enabled = !saving && !front.isEmpty && !back.isEmpty,
        )
    }
}

@Composable
fun StudyScreen(state: StudyState?, onBack: () -> Unit, onReveal: () -> Unit, onRate: (Rating) -> Unit) {
    // Quality refresh on page turn / reveal so ink ghosting clears (Boox only).
    val view = LocalView.current
    LaunchedEffect(state?.index, state?.revealed, state?.done) {
        if (state != null) view.post { refreshEink(view) }
    }
    Column(Modifier.fillMaxSize().padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        TopBar("Study", onBack) { if (state != null && !state.done) EText("${state.index + 1} / ${state.queue.size}", bold = true) }
        when {
            state == null -> EText("Loading…")
            state.done -> {
                EText(if (state.queue.isEmpty()) "Nothing is due." else "All done for today.", size = 22.sp, bold = true)
                EButton("Back to decks", onBack, filled = true)
            }
            else -> {
                val card = state.queue[state.index]
                val frontInk = remember(card.id) { card.front.toInk() }
                val backInk = remember(card.id) { card.back.toInk() }
                BoxWithConstraints(Modifier.fillMaxWidth().weight(1f)) {
                    if (!state.revealed) {
                        val w = minOf(maxWidth, maxHeight * frontInk.aspect)
                        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            InkCanvas(frontInk, Modifier.width(w))
                        }
                    } else if (maxWidth > maxHeight) {
                        val w = minOf((maxWidth - 12.dp) / 2, maxHeight * frontInk.aspect)
                        Row(
                            Modifier.fillMaxSize(),
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            InkCanvas(frontInk, Modifier.width(w))
                            InkCanvas(backInk, Modifier.width(w))
                        }
                    } else {
                        val w = minOf(maxWidth, ((maxHeight - 12.dp) / 2) * frontInk.aspect)
                        Column(
                            Modifier.fillMaxSize(),
                            verticalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterVertically),
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            InkCanvas(frontInk, Modifier.width(w))
                            InkCanvas(backInk, Modifier.width(w))
                        }
                    }
                }
                if (!state.revealed) {
                    EButton("Show answer", onReveal, Modifier.fillMaxWidth(), filled = true)
                } else {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Rating.entries.forEach { r ->
                            val days = Scheduler.next(card.srs(), r).intervalDays
                            EButton(
                                "${r.name.lowercase().replaceFirstChar { it.uppercase() }}\n${Scheduler.formatInterval(days)}",
                                { onRate(r) }, Modifier.weight(1f), filled = r == Rating.GOOD,
                            )
                        }
                    }
                }
            }
        }
    }
}
