package dev.decryptic.ui

import android.graphics.Bitmap
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.focusable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Info
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.key.utf16CodePoint
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.decryptic.R
import dev.decryptic.model.Cell
import dev.decryptic.model.Direction
import dev.decryptic.model.Entry
import dev.decryptic.model.Puzzle
import dev.decryptic.model.SolveState
import dev.decryptic.ui.theme.LocalIsTv

/** Everything the solve screen can ask for. */
class SolveActions(
    val onBack: () -> Unit,
    val onTap: (Cell) -> Unit,
    val onTapAt: (Cell, Long) -> Unit,
    val onSwitch: () -> Unit,
    val onLetter: (String) -> Unit,
    val onBackspace: () -> Unit,
    val onMove: (dRow: Int, dCol: Int) -> Boolean,
    val onSelectEntry: (Entry) -> Unit,
    val onNextEntry: (forward: Boolean) -> Unit,
    val loadPicture: suspend () -> Bitmap?,
    val loadTitleImage: suspend (Puzzle) -> ImageBitmap? = { null },
)

@Composable
fun SolveScreen(
    puzzle: Puzzle,
    state: SolveState,
    actions: SolveActions,
    modifier: Modifier = Modifier,
    /** Open the how-to guide right away (the first time a puzzle is opened). */
    showGuide: Boolean = false,
    onGuideDismissed: () -> Unit = {},
    /** The clues are still being read from the picture. */
    readingClues: Boolean = false,
) {
    var guideOpen by remember { mutableStateOf(showGuide) }
    val tv = LocalIsTv.current
    val entry = state.selectedEntry

    // The clue as printed, always shown under the text read from it: a misread letter is plain to see.
    // Needs to know where the clues are printed, which reading them on the device notes (Claude doesn't).
    var page by remember { mutableStateOf<Bitmap?>(null) }
    val located = puzzle.clues.any { it.areas.isNotEmpty() }
    LaunchedEffect(located) { if (located && page == null) page = actions.loadPicture() }
    val spot = entry?.let { puzzle.clueSpot(it) }
    val printed = remember(page, spot) {
        val p = page
        if (p == null || spot == null) null else cropClue(p, spot, puzzle.rightToLeft)?.asImageBitmap()
    }

    // Confetti the moment the last empty cell is filled (not when a finished puzzle is opened).
    val complete = state.isComplete()
    var wasComplete by remember { mutableStateOf(complete) }
    var celebrations by remember { mutableIntStateOf(0) }
    LaunchedEffect(complete) {
        if (complete && !wasComplete) celebrations++
        wasComplete = complete
    }

    val keyRows = remember(puzzle.rightToLeft, tv) { solveKeyRows(puzzle.rightToLeft, tv) }

    // TV: the keyboard always holds the focus, and the screen follows the grid's cursor. Viewing, the
    // arrows move the cursor around the grid and OK starts typing. Typing, the arrows move between the
    // keys and OK presses one. The mode key, or Back, returns to viewing.
    var typing by remember { mutableStateOf(false) }
    var highlight by remember { mutableStateOf(KeyPos(0, 0)) }
    // Where typing starts again: the last letter (or ⌫ or ⇄) pressed.
    var lastKey by remember { mutableStateOf(KeyPos(0, 0)) }
    fun setTyping(on: Boolean) {
        typing = on
        if (on) highlight = lastKey
    }
    // A letter that finishes the entry (its last cell, or its last empty one) ends typing: the arrows
    // move around the grid again, with the cursor already on the next entry in the same direction.
    fun typeKey(letter: String) {
        if (tv && typing && state.inputFinishesEntry()) setTyping(false)
        actions.onLetter(letter)
    }
    fun press(key: SolveKey) {
        when (key) {
            is SolveKey.Letter -> typeKey(key.letter)
            SolveKey.Backspace -> actions.onBackspace()
            SolveKey.Switch -> actions.onSwitch()
            SolveKey.Guide -> guideOpen = true
            SolveKey.Mode -> setTyping(!typing)
        }
    }
    val keyboardFocus = remember { FocusRequester() }
    LaunchedEffect(guideOpen) {
        if (tv && !guideOpen) {
            // The keyboard is laid out (composed inside BoxWithConstraints) only after this first runs.
            withFrameNanos { }
            runCatching { keyboardFocus.requestFocus() }
        }
    }
    BackHandler(enabled = tv && typing && !guideOpen) { setTyping(false) }
    val onTvKey: (KeyEvent) -> Boolean = { e ->
        handleTvKey(
            e, actions, typing,
            onType = { typeKey(it) },
            moveKey = { dRow, dCol -> highlight = neighbour(keyRows, highlight, dRow, dCol) },
            press = {
                if (!typing) {
                    setTyping(true)
                } else {
                    val key = keyRows[highlight.row][highlight.col]
                    if (key is SolveKey.Letter || key == SolveKey.Backspace || key == SolveKey.Switch) lastKey = highlight
                    press(key)
                }
            },
        )
    }
    // Phone: the grid takes taps, and a hardware keyboard's keys while it has the focus.
    val gridFocus = remember { FocusRequester() }

    BoxWithConstraints(modifier.fillMaxSize().padding(screenPadding())) {
        val landscape = maxWidth > maxHeight
        val keyboard: @Composable (Modifier) -> Unit = { m ->
            Column(m, verticalArrangement = Arrangement.spacedBy(4.dp)) {
                if (tv) {
                    // What the arrows and OK do right now.
                    Text(
                        stringResource(if (typing) R.string.mode_typing_hint else R.string.mode_viewing_hint),
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 4.dp).testTag("modeHint"),
                    )
                }
                LetterKeyboard(
                    rows = keyRows,
                    onKey = { press(it) },
                    modifier = if (tv) Modifier.focusRequester(keyboardFocus).onKeyEvent(onTvKey).focusable() else Modifier,
                    keyHeight = if (tv) 36.dp else 44.dp,
                    highlighted = when {
                        !tv -> null
                        typing -> keyRows[highlight.row][highlight.col]
                        else -> SolveKey.Mode
                    },
                    typing = !tv || typing,
                )
            }
        }
        val topBar: @Composable () -> Unit = {
            TopBar(
                puzzle.textTitle(),
                onBack = actions.onBack,
                titleContent = { PuzzleTitle(puzzle, actions.loadTitleImage, MaterialTheme.typography.titleLarge, 40.dp) },
            ) {
                // On a TV the focus never leaves the keyboard, so the guide is a key there.
                if (!tv) RingIconButton(Icons.Filled.Info, stringResource(R.string.guide_title), { guideOpen = true })
            }
        }
        val clueBar: @Composable () -> Unit = {
            ClueBar(
                puzzle, entry,
                onPrev = { actions.onNextEntry(false) },
                onNext = { actions.onNextEntry(true) },
                reading = readingClues,
                printed = printed,
                approximate = spot?.approximate ?: false,
                // Above the grid (a phone held upright), the bar must keep its height from clue to clue:
                // otherwise the grid would move between the two taps of a double tap.
                steady = located && !landscape,
            )
        }
        val grid: @Composable (Modifier) -> Unit = { m ->
            CrosswordGrid(
                grid = state.grid,
                letters = state.letters,
                selection = state.selection,
                onCellTap = actions.onTap,
                modifier = m,
                onKey = if (tv) null else { e -> handleGridKey(e, state, actions) },
                focusRequester = if (tv) null else gridFocus,
            )
        }

        if (landscape) {
            Row(Modifier.fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(20.dp)) {
                Box(Modifier.fillMaxHeight().weight(1.1f), contentAlignment = Alignment.Center) {
                    grid(Modifier.fillMaxHeight().padding(vertical = 8.dp))
                }
                Column(Modifier.fillMaxHeight().weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    topBar()
                    clueBar()
                    ClueList(puzzle, state, actions.onSelectEntry, Modifier.weight(1f))
                    keyboard(Modifier.padding(bottom = 4.dp))
                }
            }
        } else {
            Column(Modifier.fillMaxSize()) {
                topBar()
                Column(Modifier.padding(horizontal = 8.dp).weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    clueBar()
                    grid(Modifier.fillMaxWidth())
                    ClueList(puzzle, state, actions.onSelectEntry, Modifier.weight(1f))
                }
                keyboard(Modifier.padding(horizontal = 6.dp, vertical = 8.dp))
            }
        }
        Celebration(celebrations)
    }

    LaunchedEffect(Unit) { if (!tv) runCatching { gridFocus.requestFocus() } }

    if (guideOpen) {
        SolveGuide(onDismiss = {
            guideOpen = false
            onGuideDismissed()
        })
    }
}

/**
 * The TV remote on the solve screen, where the keyboard keeps the focus. Viewing, the arrows move the
 * grid's cursor; typing, they move between the keys. Either way they're always taken, so the focus never
 * leaves the keyboard. OK presses the highlighted key (viewing: starts typing). A hardware keyboard still
 * types, deletes and switches direction (space). Back is left to the screen: from typing it returns to
 * viewing, from viewing it leaves the puzzle. A letter that finishes the entry returns to viewing too.
 */
private fun handleTvKey(
    e: KeyEvent,
    actions: SolveActions,
    typing: Boolean,
    onType: (String) -> Unit,
    moveKey: (dRow: Int, dCol: Int) -> Unit,
    press: () -> Unit,
): Boolean {
    if (e.type != KeyEventType.KeyDown) return false
    val arrow = when (e.key) {
        Key.DirectionUp -> -1 to 0
        Key.DirectionDown -> 1 to 0
        Key.DirectionLeft -> 0 to -1
        Key.DirectionRight -> 0 to 1
        else -> null
    }
    if (arrow != null) {
        if (typing) moveKey(arrow.first, arrow.second) else actions.onMove(arrow.first, arrow.second)
        return true
    }
    return when (e.key) {
        Key.DirectionCenter, Key.Enter, Key.NumPadEnter -> { if (e.nativeKeyEvent.repeatCount == 0) press(); true }
        Key.Backspace, Key.Delete -> { actions.onBackspace(); true }
        Key.Spacebar -> { actions.onSwitch(); true }
        else -> typeLetter(e, onType)
    }
}

/** A phone's hardware keyboard (or D-pad) on the focused grid. */
private fun handleGridKey(e: KeyEvent, state: SolveState, actions: SolveActions): Boolean {
    if (e.type != KeyEventType.KeyDown) return false
    return when (e.key) {
        Key.DirectionUp -> actions.onMove(-1, 0)
        Key.DirectionDown -> actions.onMove(1, 0)
        Key.DirectionLeft -> actions.onMove(0, -1)
        Key.DirectionRight -> actions.onMove(0, 1)
        Key.DirectionCenter, Key.Enter, Key.NumPadEnter -> {
            val cell = state.selection?.cell
            if (cell != null && e.nativeKeyEvent.repeatCount == 0) actions.onTapAt(cell, e.nativeKeyEvent.eventTime)
            true
        }
        Key.Backspace, Key.Delete -> { actions.onBackspace(); true }
        Key.Spacebar -> { actions.onSwitch(); true }
        else -> typeLetter(e, actions.onLetter)
    }
}

private fun typeLetter(e: KeyEvent, onType: (String) -> Unit): Boolean {
    val cp = e.utf16CodePoint
    if (cp <= 0 || !Character.isLetter(cp)) return false
    onType(String(Character.toChars(cp)).uppercase())
    return true
}

@Composable
fun entryLabel(entry: Entry): String =
    "${entry.number} " + stringResource(if (entry.direction == Direction.ACROSS) R.string.across else R.string.down)

/**
 * The clue of the selected entry, always in view: its text as read and, under it, the clue as [printed] in
 * the picture. For a clue that wasn't read, [printed] is the part of the page it's in ([approximate]).
 * [steady] keeps the bar the same height for every clue.
 */
@Composable
private fun ClueBar(
    puzzle: Puzzle,
    entry: Entry?,
    onPrev: () -> Unit,
    onNext: () -> Unit,
    reading: Boolean,
    printed: ImageBitmap?,
    approximate: Boolean,
    steady: Boolean,
) {
    val tv = LocalIsTv.current
    Surface(
        color = MaterialTheme.colorScheme.secondaryContainer,
        contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
        shape = RoundedCornerShape(14.dp),
        modifier = Modifier.fillMaxWidth().heightIn(min = 64.dp).testTag("clueBar"),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(horizontal = 4.dp, vertical = 6.dp)) {
            if (!tv) RingIconButton(Icons.AutoMirrored.Filled.KeyboardArrowLeft, stringResource(R.string.previous_clue), onPrev)
            Column(Modifier.weight(1f).padding(horizontal = if (tv) 12.dp else 4.dp)) { PuzzleDirection(puzzle.rightToLeft) {
                if (entry == null) {
                    Text(stringResource(R.string.tap_a_cell), style = MaterialTheme.typography.bodyLarge)
                } else {
                    val clue = puzzle.clueFor(entry)
                    val text = clue?.let { c -> listOf(c.text, c.enumeration).filter { it.isNotBlank() }.joinToString(" ") }
                        ?.ifBlank { null }
                    Text(
                        entryLabel(entry) + "  ·  " + stringResource(R.string.letters_count, entry.length),
                        // The label is in the app's language: keep its own direction, aligned with the clue.
                        style = MaterialTheme.typography.labelLarge.copy(textDirection = TextDirection.Content),
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    val style = MaterialTheme.typography.titleMedium.copy(textDirection = TextDirection.Content)
                    // Steady: room for two lines of text and the print, the same for every clue.
                    val room = with(LocalDensity.current) { (style.lineHeight * 2).toDp() } + 4.dp + PRINTED_HEIGHT
                    Column(if (steady) Modifier.fillMaxWidth().height(room) else Modifier.fillMaxWidth()) { Text(
                        text = text ?: stringResource(
                            when {
                                printed != null && approximate -> R.string.original_clue_approximate
                                reading -> R.string.clues_being_read
                                else -> R.string.no_clue_text
                            },
                        ),
                        style = style,
                        maxLines = if (steady) 2 else 3,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.fillMaxWidth().alpha(if (text == null) 0.6f else 1f),
                    )
                    printed?.let { ClueImage(it, maxHeight = if (steady) PRINTED_HEIGHT else 96.dp, Modifier.padding(top = 4.dp)) } }
                }
            } }
            if (!tv) RingIconButton(Icons.AutoMirrored.Filled.KeyboardArrowRight, stringResource(R.string.next_clue), onNext)
        }
    }
}

/** Room for the printed clue on a phone: three lines of print at a readable size. */
private val PRINTED_HEIGHT = 72.dp

private sealed interface ClueRow {
    data class Header(val direction: Direction) : ClueRow
    data class Item(val entry: Entry) : ClueRow
}

@Composable
private fun ClueList(puzzle: Puzzle, state: SolveState, onSelect: (Entry) -> Unit, modifier: Modifier = Modifier) {
    val rows = remember(puzzle.grid) {
        buildList {
            add(ClueRow.Header(Direction.ACROSS))
            puzzle.grid.across.forEach { add(ClueRow.Item(it)) }
            add(ClueRow.Header(Direction.DOWN))
            puzzle.grid.down.forEach { add(ClueRow.Item(it)) }
        }
    }
    val selected = state.selectedEntry?.key
    // On TV the list only shows the clues: with a remote, focus should go straight from the grid to the keyboard.
    val tv = LocalIsTv.current
    val listState = rememberLazyListState()
    LaunchedEffect(selected) {
        val i = rows.indexOfFirst { it is ClueRow.Item && it.entry.key == selected }
        if (i >= 0) {
            val visible = listState.layoutInfo.visibleItemsInfo
            if (visible.none { it.index == i } || visible.lastOrNull()?.index == i) listState.animateScrollToItem(maxOf(0, i - 1))
        }
    }
    PuzzleDirection(puzzle.rightToLeft) { LazyColumn(modifier.fillMaxWidth().testTag("clueList"), state = listState, contentPadding = PaddingValues(vertical = 4.dp)) {
        items(rows, key = { r -> if (r is ClueRow.Item) "${r.entry.number}${r.entry.direction}" else "h${(r as ClueRow.Header).direction}" }) { row ->
            when (row) {
                is ClueRow.Header -> Text(
                    stringResource(if (row.direction == Direction.ACROSS) R.string.across else R.string.down),
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.secondary,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(start = 12.dp, top = 10.dp, bottom = 4.dp),
                )
                is ClueRow.Item -> ClueListItem(puzzle, row.entry, row.entry.key == selected, state.isSolved(row.entry), selectable = !tv) { onSelect(row.entry) }
            }
        }
    } }
}

@Composable
private fun ClueListItem(puzzle: Puzzle, entry: Entry, selected: Boolean, solved: Boolean, selectable: Boolean, onClick: () -> Unit) {
    val interaction = remember { MutableInteractionSource() }
    val shape = RoundedCornerShape(10.dp)
    val clue = puzzle.clueFor(entry)
    val content: @Composable () -> Unit = { ClueListItemContent(entry, clue, selected, solved) }
    val color = if (selected) MaterialTheme.colorScheme.secondaryContainer else MaterialTheme.colorScheme.surface
    val modifier = Modifier.fillMaxWidth().padding(horizontal = 2.dp, vertical = 1.dp)
    if (selectable) {
        Surface(onClick = onClick, shape = shape, color = color, interactionSource = interaction, modifier = modifier.focusRing(interaction, shape), content = content)
    } else {
        Surface(shape = shape, color = color, modifier = modifier, content = content)
    }
}

@Composable
private fun ClueListItemContent(entry: Entry, clue: dev.decryptic.model.Clue?, selected: Boolean, solved: Boolean) {
    run {
        Row(Modifier.padding(horizontal = 10.dp, vertical = 8.dp), verticalAlignment = Alignment.Top) {
            Text("${entry.number}.", fontWeight = FontWeight.Bold, modifier = Modifier.width(32.dp))
            Text(
                text = clue?.let { c -> listOf(c.text, c.enumeration).filter { it.isNotBlank() }.joinToString(" ") }
                    ?: "(${entry.length})",
                style = MaterialTheme.typography.bodyLarge.copy(textDirection = TextDirection.Content),
                modifier = Modifier.weight(1f).alpha(if (solved && !selected) 0.5f else 1f),
            )
            if (solved) {
                Icon(Icons.Filled.Check, contentDescription = stringResource(R.string.solved), modifier = Modifier.size(18.dp).padding(start = 4.dp))
            }
        }
    }
}
