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
import dev.decryptic.data.AppLanguage
import dev.decryptic.data.Settings
import dev.decryptic.imaging.ClueColumns
import dev.decryptic.ocr.DeviceClueReader
import dev.decryptic.server.uploadPage
import dev.decryptic.imaging.GridDetection
import dev.decryptic.imaging.GridDetector
import dev.decryptic.imaging.Images
import dev.decryptic.imaging.IntRect
import dev.decryptic.imaging.KnownGrids
import dev.decryptic.imaging.LumaImage
import dev.decryptic.imaging.NormRect
import dev.decryptic.imaging.TitleStrip
import dev.decryptic.model.Cell
import dev.decryptic.model.Clue
import dev.decryptic.model.Direction
import dev.decryptic.model.Entry
import dev.decryptic.model.EntryKey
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
    data object Solve : Screen
    data object Settings : Screen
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
    /** Where the title printed above the grid is, in bitmap pixels; null when there is none. */
    val titleRect: IntRect? = null,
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

    /** The id of the puzzle whose clues are being read from its picture, if any. */
    private val _readingClues = MutableStateFlow<String?>(null)
    val readingClues: StateFlow<String?> = _readingClues.asStateFlow()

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
        // Saved before its clues were read (e.g. the app was closed while reading): read them now.
        if (p.clues.isEmpty() && _readingClues.value != p.id) rereadClues(p)
    }

    fun imageFile(p: Puzzle): File? = p.imageFile?.let { repo.imageFile(it) }?.takeIf { it.exists() }

    fun titleImageFile(p: Puzzle): File? = p.titleImageFile?.let { repo.imageFile(it) }?.takeIf { it.exists() }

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
                    val boxes = GridDetector.findCandidates(luma)
                    Loaded(bmp, luma, boxes.map { it.toNorm(luma.width, luma.height) }, recognizeKnownGrid(luma, boxes))
                }.getOrNull()
            }
            if (loaded == null) {
                _busy.value = null
                _message.value = UserMessage.CannotOpenImage
                return@launch
            }
            val known = loaded.known
            val index = known?.index ?: 0
            val crop = loaded.candidates.getOrNull(index)?.let { pad(it, 0.01f) } ?: NormRect(0.05f, 0.05f, 0.95f, 0.95f)
            val draft = Draft(
                file, loaded.bitmap, loaded.luma, loaded.candidates, index, crop,
                detection = known?.detection, titleRect = known?.titleRect,
            )
            stopReceiving()
            if (known != null) {
                // The known grid was found: no need to frame or check it. Straight to solving.
                saveAndSolve(draft)
                _busy.value = null
                return@launch
            }
            _busy.value = null
            _draft.value = draft
            if (_stack.value.last() == Screen.Receive) replaceTop(Screen.Crop) else navigate(Screen.Crop)
        }
    }

    private class Loaded(val bitmap: Bitmap, val luma: LumaImage, val candidates: List<NormRect>, val known: KnownGrid?)

    private class KnownGrid(val index: Int, val detection: GridDetection, val titleRect: IntRect?)

    /** The first candidate that is a known grid (e.g. this week's "תרתי משמע"), with its blocks made exact. */
    private fun recognizeKnownGrid(luma: LumaImage, boxes: List<IntRect>): KnownGrid? {
        boxes.take(3).forEachIndexed { i, box ->
            val found = GridDetector.detect(luma, box) ?: return@forEachIndexed
            val blocks = KnownGrids.match(found) ?: return@forEachIndexed
            val detection = found.copy(blocks = blocks)
            return KnownGrid(i, detection, TitleStrip.find(luma, detection.bounds))
        }
        return null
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
            // A known grid (a few misread cells at most) is used exactly and needs no manual check.
            val knownBlocks = found?.let { KnownGrids.match(it) }
            val detection = when {
                found == null -> evenGrid(region, 13, 13)
                knownBlocks != null -> found.copy(blocks = knownBlocks)
                else -> found
            }
            val titleRect = withContext(Dispatchers.Default) { TitleStrip.find(d.luma, detection.bounds) }
            _busy.value = null
            if (knownBlocks == null && (found == null || found.confidence < 0.25f)) _message.value = UserMessage.GridUnclear
            _draft.value = d.copy(detection = detection, titleRect = titleRect)
            navigate(Screen.GridEdit)
            if (knownBlocks != null) confirmGrid()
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
            val detection = redone ?: evenGrid(region, r, c)
            val titleRect = withContext(Dispatchers.Default) { TitleStrip.find(d.luma, detection.bounds) }
            _draft.update { it?.copy(detection = detection, titleRect = titleRect) }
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
        viewModelScope.launch {
            _busy.value = BusyReason.OPENING
            saveAndSolve(d)
            _busy.value = null
        }
    }

    /**
     * Saves the puzzle and opens it to solve right away. The clues are read from the picture meanwhile and
     * appear as soon as they're ready; any that are unclear can be compared with the picture and fixed while
     * solving.
     */
    private suspend fun saveAndSolve(d: Draft) {
        val det = d.detection ?: return
        val now = System.currentTimeMillis()
        val id = UUID.randomUUID().toString().take(8)
        val imageName = "$id.jpg"
        val titleImageName = d.titleRect?.let { "$id-title.png" }
        withContext(Dispatchers.IO) {
            runCatching { repo.imageFile(imageName).writeBytes(Images.jpeg(d.bitmap, maxDim = Images.MAX_DECODE, quality = 90)) }
            if (titleImageName != null && d.titleRect != null) {
                runCatching { repo.imageFile(titleImageName).writeBytes(Images.png(d.bitmap, d.titleRect)) }
            }
        }
        // The printed title is shown as a picture (blank text title); without one, the puzzle is named
        // after the date. Claude, when it reads the clues, may supply the title as text.
        val title = if (titleImageName != null) "" else DateFormat.getDateInstance(DateFormat.MEDIUM).format(Date(now))
        val puzzle = Puzzle(
            id = id,
            title = title,
            createdAt = now,
            rows = det.rows,
            cols = det.cols,
            blocks = det.blocks,
            rightToLeft = d.rightToLeft,
            imageFile = imageName,
            titleImageFile = titleImageName,
        )
        repo.save(puzzle)
        d.sourceFile.delete()
        _draft.value = null
        _puzzle.value = puzzle
        _solve.value = SolveState(puzzle.grid, puzzle.letters).firstCellState()
        _stack.value = listOf(Screen.Home, Screen.Solve)
        refreshPuzzles()
        val pixels = d.candidates.map { it.toPixels(d.luma.width, d.luma.height) }
        readClues(puzzle, ClueSource(d.bitmap, d.luma, det, d.titleRect, nextGridTop(pixels, det.bounds, d.luma.height), d.rightToLeft))
    }

    /** What reading the clues needs: the page, where its grid and printed title are, and where the next puzzle starts. */
    private class ClueSource(
        val bitmap: Bitmap,
        val luma: LumaImage,
        val detection: GridDetection,
        val titleRect: IntRect?,
        val bottomLimit: Int,
        val rightToLeft: Boolean,
    )

    /** The clues end where the next puzzle on the page starts, if there is one below. */
    private fun nextGridTop(candidates: List<IntRect>, grid: IntRect, pageHeight: Int) =
        candidates.filter { it.top > grid.bottom }.minOfOrNull { it.top } ?: pageHeight

    /**
     * Reads the clues of [puzzle] in the background: with Claude when there's an API key (on the device if
     * that fails), otherwise on the device, which also notes where each clue is printed.
     */
    private fun readClues(puzzle: Puzzle, source: ClueSource) {
        clueJob?.cancel()
        _readingClues.value = puzzle.id
        clueJob = viewModelScope.launch {
            try {
                val grid = puzzle.grid
                val key = settings.apiKey.value
                var result: ClueReadResult? = null
                if (key.isNotBlank()) {
                    result = readWithClaude(source, grid, key)
                    if (result is ClueReadResult.Failure) Log.w(TAG, "Claude didn't read the clues (${result.reason}); reading them on the device")
                }
                if (result !is ClueReadResult.Success) result = readOnDevice(source, grid)
                applyClues(puzzle.id, result)
            } finally {
                if (_readingClues.value == puzzle.id) _readingClues.value = null
            }
        }
    }

    private suspend fun readWithClaude(s: ClueSource, grid: Grid, key: String): ClueReadResult {
        val (page, gridJpeg) = withContext(Dispatchers.Default) {
            val crop = ClueReader.gridCrop(s.detection.bounds, s.bitmap.width, s.bitmap.height)
            Images.jpeg(s.bitmap, maxDim = 2000) to Images.jpeg(s.bitmap, crop, maxDim = 1000)
        }
        val result = ClueReader(key, notesInHebrew = settings.language.value == AppLanguage.HEBREW).read(page, gridJpeg, grid)
        if (result !is ClueReadResult.Success) return result
        if (result.notes.isNotBlank()) Log.i(TAG, "Claude's notes: ${result.notes}")
        // Only clues of entries in this grid can be filed.
        return result.copy(clues = result.clues.filter { grid.entry(EntryKey(it.number, it.direction)) != null })
    }

    private suspend fun readOnDevice(s: ClueSource, grid: Grid): ClueReadResult {
        val bounds = s.detection.bounds
        val (layout, scale) = withContext(Dispatchers.Default) {
            ClueColumns.find(s.luma, bounds, s.titleRect, s.bottomLimit, s.rightToLeft) to ClueColumns.ocrScale(bounds, s.detection.rows)
        }
        return DeviceClueReader(getApplication()).read(s.bitmap, layout, scale, grid)
    }

    /**
     * Files what was read under the puzzle, whether it's still open or not. Clues the user typed while the
     * reading ran are kept. Then says if some or all of the clues couldn't be read.
     */
    private suspend fun applyClues(id: String, result: ClueReadResult) {
        val read = result as? ClueReadResult.Success
        fun merge(p: Puzzle): Puzzle {
            if (read == null) return p
            val typed = p.clues.map { it.number to it.direction }.toSet()
            val clues = (p.clues + read.clues.filter { (it.number to it.direction) !in typed })
                .sortedWith(compareBy({ it.direction }, { it.number }))
            return p.copy(clues = clues, title = read.title.trim().ifBlank { p.title })
        }
        val open = _puzzle.value
        val updated = if (open?.id == id) {
            merge(open).also {
                _puzzle.value = it
                scheduleSave()
            }
        } else {
            val saved = repo.load(id) ?: return
            merge(saved).also {
                repo.save(it)
                refreshPuzzles()
            }
        }
        val missing = updated.grid.entries.count { updated.clueFor(it) == null }
        when {
            read == null || read.clues.isEmpty() -> _message.value = UserMessage.CluesFailed
            missing > 0 -> _message.value = UserMessage.CluesMissing
        }
    }

    /**
     * For a puzzle saved before its clues were read: finds its grid on the saved picture again and reads them.
     */
    private fun rereadClues(p: Puzzle) {
        val file = imageFile(p) ?: return
        _readingClues.value = p.id
        viewModelScope.launch {
            val source = withContext(Dispatchers.Default) {
                runCatching {
                    val bmp = Images.decode(file) ?: return@runCatching null
                    val luma = Images.toLuma(bmp)
                    val boxes = GridDetector.findCandidates(luma)
                    val det = boxes.take(5).firstNotNullOfOrNull { b ->
                        GridDetector.detect(luma, b)?.takeIf { it.rows == p.rows && it.cols == p.cols }
                    } ?: return@runCatching null
                    ClueSource(bmp, luma, det, TitleStrip.find(luma, det.bounds), nextGridTop(boxes, det.bounds, luma.height), p.rightToLeft)
                }.getOrNull()
            }
            if (source == null) {
                if (_readingClues.value == p.id) _readingClues.value = null
                Log.w(TAG, "couldn't find the grid of ${p.id} on its picture to read the clues")
            } else {
                readClues(p, source)
            }
        }
    }

    private fun upsertClue(clues: List<Clue>, entry: Entry, text: String, enumeration: String): List<Clue> {
        val existing = clues.firstOrNull { it.number == entry.number && it.direction == entry.direction }
        val others = clues.filterNot { it === existing }
        // Where the clue is printed stays known after its text is corrected.
        val areas = existing?.areas.orEmpty()
        val updated = if (text.isBlank() && enumeration.isBlank() && areas.isEmpty()) others
        else others + Clue(entry.number, entry.direction, text.trim(), enumeration.trim(), areas)
        return updated.sortedWith(compareBy({ it.direction }, { it.number }))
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
            pageHtml = { uploadPage(hebrew = settings.language.value == AppLanguage.HEBREW) },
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

    fun setLanguage(language: AppLanguage) = settings.setLanguage(language)

    fun markGuideShown() = settings.setGuideShown()

    fun saveApiKey(key: String) {
        settings.setApiKey(key)
        _message.value = UserMessage.KeySaved
    }

    override fun onCleared() {
        stopReceiving()
        currentPuzzle()?.let { p -> kotlinx.coroutines.runBlocking { repo.save(p) } }
    }

    companion object {
        private const val TAG = "Decryptic"

        fun clamp01(v: Float) = min(1f, max(0f, v))
    }
}

enum class BusyReason { LOADING_IMAGE, DETECTING, OPENING }

enum class UserMessage { CannotOpenImage, GridUnclear, GridEmpty, ServerFailed, KeySaved, NoPicker, CluesMissing, CluesFailed }
