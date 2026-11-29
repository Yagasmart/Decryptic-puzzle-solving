package dev.decryptic.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.res.stringResource
import dev.decryptic.R
import dev.decryptic.model.Cell
import dev.decryptic.model.Grid
import dev.decryptic.model.Selection
import dev.decryptic.ui.theme.GridColors
import dev.decryptic.ui.theme.LocalGridColors
import dev.decryptic.ui.theme.LocalIsTv
import kotlin.math.max
import kotlin.math.min

/**
 * The puzzle grid. Taps report the cell; with [onKey] set the grid is also focusable, for the D-pad.
 * Drawn in visual coordinates, so it never mirrors in a right-to-left UI.
 */
@Composable
fun CrosswordGrid(
    grid: Grid,
    letters: List<String>,
    selection: Selection?,
    onCellTap: (Cell) -> Unit,
    modifier: Modifier = Modifier,
    onKey: ((KeyEvent) -> Boolean)? = null,
    focusRequester: FocusRequester? = null,
) {
    val colors = LocalGridColors.current
    val tv = LocalIsTv.current
    val description = stringResource(R.string.grid_description)
    val measurer = rememberTextMeasurer()
    var focused by remember { mutableStateOf(false) }
    val entryCells = remember(grid, selection) {
        selection?.let { grid.entryAt(it.cell, it.direction)?.cells?.toSet() }.orEmpty()
    }
    var keyModifier: Modifier = Modifier
    if (onKey != null) {
        keyModifier = keyModifier
            .then(if (focusRequester != null) Modifier.focusRequester(focusRequester) else Modifier)
            .onFocusChanged { focused = it.isFocused }
            .onKeyEvent(onKey)
            .focusable()
    }
    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
        Box(
            modifier
                .aspectRatio(grid.cols / grid.rows.toFloat())
                .testTag("grid")
                .semantics { contentDescription = description }
                .then(keyModifier)
                .pointerInput(grid, onCellTap) {
                    detectTapGestures { o ->
                        val c = (o.x / (size.width / grid.cols.toFloat())).toInt().coerceIn(0, grid.cols - 1)
                        val r = (o.y / (size.height / grid.rows.toFloat())).toInt().coerceIn(0, grid.rows - 1)
                        onCellTap(Cell(r, c))
                    }
                },
        ) {
            Canvas(Modifier.fillMaxSize()) {
                drawPuzzle(grid, colors, measurer, letters, selection?.cell, entryCells)
                if (focused && tv) {
                    val w = 3.dp(this)
                    drawRect(colors.focus, topLeft = Offset(w / 2, w / 2), size = Size(size.width - w, size.height - w), style = Stroke(w))
                }
            }
        }
    }
}

private fun Int.dp(scope: DrawScope) = this * scope.density

/** Draws cells, highlight, lines, numbers and letters into the whole draw area. */
fun DrawScope.drawPuzzle(
    grid: Grid,
    colors: GridColors,
    measurer: TextMeasurer,
    letters: List<String>,
    cursor: Cell?,
    entryCells: Set<Cell>,
    blockAlpha: Float = 1f,
    paperAlpha: Float = 1f,
) {
    val cw = size.width / grid.cols
    val ch = size.height / grid.rows
    if (paperAlpha > 0f) drawRect(colors.paper, alpha = paperAlpha)
    for (r in 0 until grid.rows) for (c in 0 until grid.cols) {
        val topLeft = Offset(c * cw, r * ch)
        val cell = Cell(r, c)
        when {
            grid.isBlock(r, c) -> drawRect(colors.block, topLeft, Size(cw, ch), alpha = blockAlpha)
            cell == cursor -> drawRect(colors.cursor, topLeft, Size(cw, ch))
            cell in entryCells -> drawRect(colors.entry, topLeft, Size(cw, ch))
        }
    }
    val thin = max(1f, min(cw, ch) * 0.03f)
    for (k in 0..grid.cols) drawLine(colors.line, Offset(k * cw, 0f), Offset(k * cw, size.height), thin)
    for (k in 0..grid.rows) drawLine(colors.line, Offset(0f, k * ch), Offset(size.width, k * ch), thin)
    drawRect(colors.line, style = Stroke(thin * 2.5f))

    val numberStyle = TextStyle(color = colors.number, fontSize = (ch * 0.24f).toSp(), fontWeight = FontWeight.Medium)
    val letterStyle = TextStyle(color = colors.letter, fontSize = (ch * 0.56f).toSp(), fontWeight = FontWeight.SemiBold)
    for (r in 0 until grid.rows) for (c in 0 until grid.cols) {
        if (grid.isBlock(r, c)) continue
        val cell = Cell(r, c)
        val n = grid.numberAt(cell)
        if (n > 0) {
            val layout = measurer.measure(n.toString(), numberStyle)
            val x = if (grid.rightToLeft) (c + 1) * cw - layout.size.width - cw * 0.08f else c * cw + cw * 0.08f
            drawText(layout, topLeft = Offset(x, r * ch + ch * 0.03f))
        }
        val letter = letters.getOrElse(grid.index(cell)) { "" }
        if (letter.isNotEmpty()) {
            val layout = measurer.measure(letter, letterStyle)
            drawText(
                layout,
                topLeft = Offset(c * cw + (cw - layout.size.width) / 2f, r * ch + (ch - layout.size.height) / 2f + ch * 0.07f),
            )
        }
    }
}
