package dev.decryptic.ui

import android.app.Application
import android.app.UiModeManager
import android.content.Context
import android.content.res.Configuration
import android.graphics.Bitmap
import android.net.Uri
import android.os.SystemClock
import android.util.Log
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import dev.decryptic.claude.ClueReadResult
import dev.decryptic.claude.ClueReader
import dev.decryptic.data.PuzzleRepository
import dev.decryptic.data.Settings
import dev.decryptic.imaging.GridDetection
import dev.decryptic.imaging.GridDetector
import dev.decryptic.imaging.Images
import dev.decryptic.imaging.IntRect
import dev.decryptic.imaging.LumaImage
import dev.decryptic.imaging.NormRect
import dev.decryptic.model.Cell
import dev.decryptic.model.Clue
import dev.decryptic.model.Direction
import dev.decryptic.model.Entry
import dev.decryptic.model.Grid
import dev.decryptic.model.Letters
import dev.decryptic.model.Puzzle
import dev.decryptic.model.SolveState
import dev.decryptic.server.UploadServer
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.text.DateFormat
import java.util.Date
import java.util.UUID
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

sealed interface Screen {
    data object Home : Screen
    data object Receive : Screen
    data object Crop : Screen
    data object GridEdit : Screen
    data object Clues : Screen
    data object Solve : Screen
    data object Settings : Screen
}

/** Where reading the clues with Claude stands. */
sealed interface ClueStatus {
    data object Idle : ClueStatus
    data object Reading : ClueStatus
    data class Done(val notes: String, val unmatched: List<Clue>) : ClueStatus
    data class Failed(val reason: ClueReadResult.Reason, val detail: String) : ClueStatus
}

/** A puzzle being imported from a picture, before it is saved. */
data class Draft(
    val sourceFile: File,
    val bitmap: Bitmap,
    val luma: LumaImage,
    val candidates: List<NormRect>,
    val candidateIndex: Int,
    val crop: NormRect,
    /** Grid lines and blocks, in bitmap pixels. */
    val detection: GridDetection? = null,
    val rightToLeft: Boolean = true,
    val clues: List<Clue> = emptyList(),
    val clueStatus: ClueStatus = ClueStatus.Idle,
    val title: String = "",
) {
    val grid: Grid? get() = detection?.let { Grid(it.rows, it.cols, it.blocks, rightToLeft) }
}

data class ReceiveState(val urls: List<String>, val lastEvent: ReceiveEvent? = null, val visit: UploadServer.Visit? = null)

enum class ReceiveEvent { KEY_SAVED }

class AppViewModel(app: Application) : AndroidViewModel(app) {
    private val repo = PuzzleRepository(File(app.filesDir, "puzzles"))
    val settings = Settings(app)

    val isTv: Boolean = (app.getSystemService(Context.UI_MODE_SERVICE) as UiModeManager).currentModeType ==
        Configuration.UI_MODE_TYPE_TELEVISION

    private val _stack = MutableStateFlow<List<Screen>>(listOf(Screen.Home))
    val stack: StateFlow<List<Screen>> = _stack.asStateFlow()

    private val _puzzles = MutableStateFlow<List<Puzzle>>(emptyList())
    val puzzles: StateFlow<List<Puzzle>> = _puzzles.asStateFlow()

    private val _draft = MutableStateFlow<Draft?>(null)
    val draft: StateFlow<Draft?> = _draft.asStateFlow()

    private val _puzzle = MutableStateFlow<Puzzle?>(null)
    val puzzle: StateFlow<Puzzle?> = _puzzle.asStateFlow()

    private val _solve = MutableStateFlow<SolveState?>(null)
    val solve: StateFlow<SolveState?> = _solve.asStateFlow()

    /** Non-null while something slow runs; the text says what. */
    private val _busy = MutableStateFlow<BusyReason?>(null)
    val busy: StateFlow<BusyReason?> = _busy.asStateFlow()

    private val _message = MutableStateFlow<UserMessage?>(null)
    val message: StateFlow<UserMessage?> = _message.asStateFlow()

    private val _receive = MutableStateFlow<ReceiveState?>(null)
    val receive: StateFlow<ReceiveState?> = _receive.asStateFlow()

    private var server: UploadServer? = null
    private var saveJob: Job? = null
    private var clueJob: Job? = null

    init {
        refreshPuzzles()
    }

    // ---- Navigation ----

    fun navigate(screen: Screen) = _stack.update { it + screen }

    /** Returns false when already at the home screen, so the activity can close. */
    fun back(): Boolean {
        val current = _stack.value
        if (current.size <= 1) return false
        leaving(current.last())
        _stack.value = current.dropLast(1)
        return true
    }

    private fun replaceTop(screen: Screen) = _stack.update { it.dropLast(1) + screen }

    private fun leaving(screen: Screen) {
        when (screen) {
            Screen.Receive -> stopReceiving()
            Screen.Solve -> { flushSave(); refreshPuzzles() }
            Screen.Crop -> _draft.value = null
            Screen.Clues -> clueJob?.cancel()
            else -> Unit
        }
    }

    fun goHome() {
        _stack.value.drop(1).reversed().forEach(::leaving)
        _stack.value = listOf(Screen.Home)
    }

    fun dismissMessage() { _message.value = null }

    fun showNoPicker() { _message.value = UserMessage.NoPicker }

    // ---- Home ----

    fun refreshPuzzles() {
        viewModelScope.launch { _puzzles.value = repo.list() }
    }

    fun deletePuzzle(p: Puzzle) {
        viewModelScope.launch {
            repo.delete(p)
            refreshPuzzles()
        }
    }

    fun openPuzzle(p: Puzzle) {
        // Puzzles saved before final letters were normalised may still hold ך ם ן ף ץ.
        val letters = p.letters.map(Letters::normalize)
        _puzzle.value = p
        _solve.value = SolveState(p.grid, letters).firstCellState()
        if (letters != p.letters) scheduleSave()
        navigate(Screen.Solve)
    }

    fun imageFile(p: Puzzle): File? = p.imageFile?.let { repo.imageFile(it) }?.takeIf { it.exists() }

    // ---- Import ----

    fun importUri(uri: Uri) {
        viewModelScope.launch {
            val file = withContext(Dispatchers.IO) { runCatching { Images.copyToCache(getApplication(), uri) }.getOrNull() }
            if (file == null) {
                _message.value = UserMessage.CannotOpenImage
            } else {
                importFile(file)
            }
        }
    }

    fun importFile(file: File) {
        viewModelScope.launch {
            _busy.value = BusyReason.LOADING_IMAGE
            val loaded = withContext(Dispatchers.Default) {
                runCatching {
                    val bmp = Images.decode(file) ?: return@runCatching null
                    val luma = Images.toLuma(bmp)
                    val candidates = GridDetector.findCandidates(luma).map { it.toNorm(luma.width, luma.height) }
                    Triple(bmp, luma, candidates)
                }.getOrNull()
            }
            _busy.value = null
            if (loaded == null) {
                _message.value = UserMessage.CannotOpenImage
                return@launch
            }
            val (bmp, luma, candidates) = loaded
            val crop = candidates.firstOrNull()?.let { pad(it, 0.01f) } ?: NormRect(0.05f, 0.05f, 0.95f, 0.95f)
            _draft.value = Draft(file, bmp, luma, candidates, 0, crop)
            if (_stack.value.last() == Screen.Receive) replaceTop(Screen.Crop) else navigate(Screen.Crop)
            stopReceiving()
        }
    }

    private fun pad(r: NormRect, by: Float) = NormRect(r.left - by, r.top - by, r.right + by, r.bottom + by).normalized()

    fun setCrop(rect: NormRect) = _draft.update { it?.copy(crop = rect.normalized()) }

    fun nextCandidate() = _draft.update { d ->
        if (d == null || d.candidates.isEmpty()) d
        else {
            val i = (d.candidateIndex + 1) % d.candidates.size
            d.copy(candidateIndex = i, crop = pad(d.candidates[i], 0.01f))
        }
    }

    fun detectGrid() {
        val d = _draft.value ?: return
        viewModelScope.launch {
            _busy.value = BusyReason.DETECTING
            val region = d.crop.toPixels(d.luma.width, d.luma.height)
            val found = withContext(Dispatchers.Default) { GridDetector.detect(d.luma, region) }
            _busy.value = null
            val detection = found ?: evenGrid(region, 13, 13)
            if (found == null || found.confidence < 0.25f) _message.value = UserMessage.GridUnclear
            _draft.value = d.copy(detection = detection)
            navigate(Screen.GridEdit)
        }
    }

    /** A blank grid spread evenly over [region], for when detection fails. */
    private fun evenGrid(region: IntRect, rows: Int, cols: Int) = GridDetection(
        rows = rows,
        cols = cols,
        blocks = List(rows * cols) { false },
        colLines = (0..cols).map { region.left + (region.width * it / cols.toFloat()).roundToInt() },
        rowLines = (0..rows).map { region.top + (region.height * it / rows.toFloat()).roundToInt() },
        confidence = 0f,
    )

    fun setGridSize(rows: Int, cols: Int) {
        val d = _draft.value ?: return
        val det = d.detection ?: return
        val r = rows.coerceIn(GridDetector.MIN_CELLS, GridDetector.MAX_CELLS)
        val c = cols.coerceIn(GridDetector.MIN_CELLS, GridDetector.MAX_CELLS)
        viewModelScope.launch {
            val region = det.bounds
            val redone = withContext(Dispatchers.Default) { GridDetector.detectWithSize(d.luma, region, r, c) }
            _draft.update { it?.copy(detection = redone ?: evenGrid(region, r, c)) }
        }
    }

    fun toggleBlock(cell: Cell) = _draft.update { d ->
        val det = d?.detection ?: return@update d
        val i = cell.row * det.cols + cell.col
        if (i !in det.blocks.indices) return@update d
        d.copy(detection = det.copy(blocks = det.blocks.toMutableList().also { it[i] = !it[i] }))
    }

    fun setRightToLeft(rtl: Boolean) = _draft.update { it?.copy(rightToLeft = rtl) }

    fun confirmGrid() {
        val d = _draft.value ?: return
        val grid = d.grid ?: return
        if (grid.entries.isEmpty()) {
            _message.value = UserMessage.GridEmpty
            return
        }
        navigate(Screen.Clues)
        if (d.clues.isEmpty() && settings.apiKey.value.isNotBlank()) readClues()
    }

    fun readClues() {
        val d = _draft.value ?: return
        val grid = d.grid ?: return
        val key = settings.apiKey.value
        clueJob?.cancel()
        _draft.update { it?.copy(clueStatus = ClueStatus.Reading) }
        clueJob = viewModelScope.launch {
            val (page, gridJpeg) = withContext(Dispatchers.Default) {
                val b = d.detection!!.bounds
                val padX = (b.width * 0.03f).roundToInt()
                val padY = (b.height * 0.03f).roundToInt()
                Images.jpeg(d.bitmap, maxDim = 2000) to
                    Images.jpeg(d.bitmap, IntRect(b.left - padX, b.top - padY, b.right + padX, b.bottom + padY), maxDim = 1000)
            }
            val result = ClueReader(key).read(page, gridJpeg, grid)
            _draft.update { cur ->
                cur ?: return@update null
                when (result) {
                    is ClueReadResult.Success -> {
                        val keys = grid.entries.map { it.number to it.direction }.toSet()
                        val (matched, unmatched) = result.clues.partition { (it.number to it.direction) in keys }
                        cur.copy(
                            clues = matched,
                            title = cur.title.ifBlank { result.title },
                            clueStatus = ClueStatus.Done(result.notes, unmatched),
                        )
                    }
                    is ClueReadResult.Failure -> cur.copy(clueStatus = ClueStatus.Failed(result.reason, result.detail))
                }
            }
        }
    }

    fun setDraftClue(entry: Entry, text: String, enumeration: String) = _draft.update { d ->
        d?.copy(clues = upsertClue(d.clues, entry, text, enumeration))
    }

    fun setDraftTitle(title: String) = _draft.update { it?.copy(title = title) }

    private fun upsertClue(clues: List<Clue>, entry: Entry, text: String, enumeration: String): List<Clue> {
        val others = clues.filterNot { it.number == entry.number && it.direction == entry.direction }
        val updated = if (text.isBlank() && enumeration.isBlank()) others
        else others + Clue(entry.number, entry.direction, text.trim(), enumeration.trim())
        return updated.sortedWith(compareBy({ it.direction }, { it.number }))
    }

    fun finishDraft() {
        val d = _draft.value ?: return
        val det = d.detection ?: return
        clueJob?.cancel()
        viewModelScope.launch {
            val now = System.currentTimeMillis()
            val id = UUID.randomUUID().toString().take(8)
            val imageName = "$id.jpg"
            withContext(Dispatchers.IO) {
                runCatching { repo.imageFile(imageName).writeBytes(Images.jpeg(d.bitmap, maxDim = Images.MAX_DECODE, quality = 90)) }
            }
            val title = d.title.ifBlank {
                DateFormat.getDateInstance(DateFormat.MEDIUM).format(Date(now))
            }
            val puzzle = Puzzle(
                id = id,
                title = title,
                createdAt = now,
                rows = det.rows,
                cols = det.cols,
                blocks = det.blocks,
                rightToLeft = d.rightToLeft,
                clues = d.clues,
                imageFile = imageName,
            )
            repo.save(puzzle)
            d.sourceFile.delete()
            _draft.value = null
            _puzzle.value = puzzle
            _solve.value = SolveState(puzzle.grid, puzzle.letters).firstCellState()
            _stack.value = listOf(Screen.Home, Screen.Solve)
            refreshPuzzles()
        }
    }

    // ---- Solve ----

    private fun updateSolve(transform: (SolveState) -> SolveState?) {
        val s = _solve.value ?: return
        val next = transform(s) ?: return
        _solve.value = next
        if (next.letters != s.letters) scheduleSave()
    }

    fun tapCell(cell: Cell, timeMillis: Long = SystemClock.uptimeMillis()) = updateSolve { it.tap(cell, timeMillis) }
    fun switchDirection() = updateSolve { it.switchDirection() }
    fun selectEntry(entry: Entry) = updateSolve { it.selectEntry(entry) }
    fun nextEntry(forward: Boolean) = updateSolve { it.nextEntry(forward) }
    fun typeLetter(letter: String) = updateSolve { it.input(letter) }
    fun backspace() = updateSolve { it.backspace() }
    fun clearEntry() = updateSolve { it.clearEntry() }

    /** Returns false when the move would leave the grid. */
    fun moveCursor(dRow: Int, dCol: Int): Boolean {
        val s = _solve.value ?: return false
        val next = s.move(dRow, dCol) ?: return false
        _solve.value = next
        return true
    }

    fun setClue(entry: Entry, text: String, enumeration: String) {
        val p = _puzzle.value ?: return
        _puzzle.value = p.copy(clues = upsertClue(p.clues, entry, text, enumeration))
        scheduleSave()
    }

    fun renamePuzzle(title: String) {
        val p = _puzzle.value ?: return
        if (title.isBlank()) return
        _puzzle.value = p.copy(title = title.trim())
        scheduleSave()
    }

    private fun currentPuzzle(): Puzzle? {
        val p = _puzzle.value ?: return null
        val s = _solve.value ?: return p
        return p.copy(letters = s.letters, updatedAt = System.currentTimeMillis())
    }

    private fun scheduleSave() {
        saveJob?.cancel()
        saveJob = viewModelScope.launch {
            delay(500)
            currentPuzzle()?.let { repo.save(it) }
        }
    }

    private fun flushSave() {
        saveJob?.cancel()
        val p = currentPuzzle() ?: return
        _puzzle.value = p
        viewModelScope.launch { repo.save(p); refreshPuzzles() }
    }

    fun onStop() {
        if (_stack.value.last() == Screen.Solve) flushSave()
    }

    // ---- Receive from phone ----

    fun startReceiving() {
        if (server != null) return
        val dir = File(getApplication<Application>().cacheDir, "received")
        val s = UploadServer(
            saveDir = dir,
            onImage = { file -> viewModelScope.launch { importFile(file) } },
            onApiKey = { key ->
                viewModelScope.launch {
                    settings.setApiKey(key)
                    _receive.update { it?.copy(lastEvent = ReceiveEvent.KEY_SAVED) }
                }
            },
            onVisit = { visit -> _receive.update { it?.copy(visit = visit) } },
            log = { Log.i("Decryptic", "upload server: $it") },
        )
        val port = runCatching { s.start() }.getOrElse {
            _message.value = UserMessage.ServerFailed
            return
        }
        server = s
        val urls = UploadServer.localAddresses().map { "http://$it:$port/${s.token}" }
        _receive.value = ReceiveState(urls)
    }

    fun stopReceiving() {
        server?.stop()
        server = null
        _receive.value = null
    }

    // ---- Settings ----

    fun saveApiKey(key: String) {
        settings.setApiKey(key)
        _message.value = UserMessage.KeySaved
    }

    override fun onCleared() {
        stopReceiving()
        currentPuzzle()?.let { p -> kotlinx.coroutines.runBlocking { repo.save(p) } }
    }

    companion object {
        fun clamp01(v: Float) = min(1f, max(0f, v))
    }
}

enum class BusyReason { LOADING_IMAGE, DETECTING }

enum class UserMessage { CannotOpenImage, GridUnclear, GridEmpty, ServerFailed, KeySaved, NoPicker }
