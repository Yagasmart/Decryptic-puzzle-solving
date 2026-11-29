package dev.decryptic.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.inset
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import dev.decryptic.R
import dev.decryptic.imaging.IntRect
import dev.decryptic.model.Cell
import dev.decryptic.model.Grid
import dev.decryptic.ui.theme.Amber
import dev.decryptic.ui.theme.LocalGridColors
import dev.decryptic.ui.theme.LocalIsTv
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

@Composable
fun GridEditScreen(
    draft: Draft,
    onToggle: (Cell) -> Unit,
    onSize: (rows: Int, cols: Int) -> Unit,
    onRightToLeft: (Boolean) -> Unit,
    onContinue: () -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val det = draft.detection ?: return
    val grid = draft.grid ?: return
    var preview by remember { mutableStateOf(false) }
    Column(modifier.fillMaxSize().padding(screenPadding())) {
        TopBar(stringResource(R.string.grid_title), onBack)
        BoxWithConstraints(Modifier.fillMaxSize()) {
            val wide = maxWidth > maxHeight
            val controls: @Composable (Modifier) -> Unit = { m ->
                Column(m.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        stringResource(if (LocalIsTv.current) R.string.grid_hint_tv else R.string.grid_hint),
                        style = MaterialTheme.typography.bodyMedium,
                    )
                    if (det.confidence < 0.35f) {
                        Text(stringResource(R.string.grid_low_confidence), color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodyMedium)
                    }
                    Stepper(stringResource(R.string.rows), det.rows, { onSize(it, det.cols) })
                    Stepper(stringResource(R.string.columns), det.cols, { onSize(det.rows, it) })
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        SecondaryButton(
                            stringResource(if (draft.rightToLeft) R.string.direction_rtl else R.string.direction_ltr),
                            { onRightToLeft(!draft.rightToLeft) },
                        )
                        SecondaryButton(stringResource(if (preview) R.string.show_overlay else R.string.show_preview), { preview = !preview })
                    }
                    Text(
                        stringResource(R.string.entry_counts, grid.across.size, grid.down.size),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    PrimaryButton(stringResource(R.string.grid_continue), onContinue, Modifier.initialFocus(), icon = Icons.Filled.Check)
                }
            }
            if (wide) {
                Row(Modifier.fillMaxSize().padding(8.dp), horizontalArrangement = Arrangement.spacedBy(20.dp)) {
                    GridOverlay(draft, grid, preview, onToggle, Modifier.weight(1f).fillMaxHeight())
                    controls(Modifier.width(320.dp))
                }
            } else {
                Column(Modifier.fillMaxSize().padding(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    GridOverlay(draft, grid, preview, onToggle, Modifier.weight(1f).fillMaxWidth())
                    controls(Modifier.fillMaxWidth())
                }
            }
        }
    }
}

@Composable
private fun Stepper(label: String, value: Int, onChange: (Int) -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(label, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.width(90.dp))
        SecondaryButton("−", { onChange(value - 1) })
        Text(value.toString(), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, modifier = Modifier.width(36.dp))
        SecondaryButton("+", { onChange(value + 1) })
    }
}

/**
 * The photo of the grid with what was detected on top: blocks tinted, lines drawn. Tap (or OK on TV) a
 * cell to switch it between block and white. In preview mode the clean, numbered grid is shown instead.
 */
@Composable
private fun GridOverlay(draft: Draft, grid: Grid, preview: Boolean, onToggle: (Cell) -> Unit, modifier: Modifier) {
    val det = draft.detection ?: return
    val image = remember(draft.bitmap) { draft.bitmap.asImageBitmap() }
    val colors = LocalGridColors.current
    val measurer = rememberTextMeasurer()
    val primary = MaterialTheme.colorScheme.primary
    var cursor by remember { mutableStateOf(Cell(0, 0)) }
    var focused by remember { mutableStateOf(false) }
    val toggle by rememberUpdatedState(onToggle)

    // Source region: the grid plus a small margin.
    val b = det.bounds
    val pad = (max(b.width, b.height) * 0.03f).roundToInt()
    val src = IntRect(b.left - pad, b.top - pad, b.right + pad, b.bottom + pad).clampTo(image.width, image.height)

    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
        BoxWithConstraints(modifier, contentAlignment = Alignment.Center) {
            val density = LocalDensity.current
            val boxW = with(density) { maxWidth.toPx() }
            val boxH = with(density) { maxHeight.toPx() }
            val aspect = if (preview) grid.cols / grid.rows.toFloat() else src.width / src.height.toFloat()
            val scale = min(boxW / aspect, boxH)
            val dispW = scale * aspect
            val dispH = scale
            val ox = (boxW - dispW) / 2f
            val oy = (boxH - dispH) / 2f
            // Image pixel -> screen.
            val sx = dispW / src.width
            val sy = dispH / src.height
            fun colX(i: Int) = if (preview) ox + dispW * i / grid.cols else ox + (det.colLines[i] - src.left) * sx
            fun rowY(i: Int) = if (preview) oy + dispH * i / grid.rows else oy + (det.rowLines[i] - src.top) * sy

            Canvas(
                Modifier
                    .fillMaxSize()
                    .onFocusChanged { focused = it.isFocused }
                    .onKeyEvent { e ->
                        if (e.type != KeyEventType.KeyDown) return@onKeyEvent false
                        val c = cursor
                        val next = when (e.key) {
                            Key.DirectionUp -> c.copy(row = c.row - 1)
                            Key.DirectionDown -> c.copy(row = c.row + 1)
                            Key.DirectionLeft -> c.copy(col = c.col - 1)
                            Key.DirectionRight -> c.copy(col = c.col + 1)
                            Key.DirectionCenter, Key.Enter, Key.NumPadEnter -> {
                                if (e.nativeKeyEvent.repeatCount == 0) toggle(c)
                                return@onKeyEvent true
                            }
                            else -> return@onKeyEvent false
                        }
                        if (!grid.inBounds(next.row, next.col)) return@onKeyEvent false
                        cursor = next
                        true
                    }
                    .focusable()
                    .pointerInput(preview, det, dispW, dispH) {
                        detectTapGestures { p ->
                            val col = (0 until grid.cols).firstOrNull { p.x >= colX(it) && p.x < colX(it + 1) }
                            val row = (0 until grid.rows).firstOrNull { p.y >= rowY(it) && p.y < rowY(it + 1) }
                            if (col != null && row != null) { cursor = Cell(row, col); toggle(Cell(row, col)) }
                        }
                    },
            ) {
                if (preview) {
                    inset(ox, oy, size.width - ox - dispW, size.height - oy - dispH) {
                        drawPuzzle(grid, colors, measurer, emptyList(), null, emptySet())
                    }
                } else {
                    drawImage(
                        image,
                        srcOffset = IntOffset(src.left, src.top),
                        srcSize = IntSize(src.width, src.height),
                        dstOffset = IntOffset(ox.roundToInt(), oy.roundToInt()),
                        dstSize = IntSize(dispW.roundToInt(), dispH.roundToInt()),
                    )
                    val tint = Color(0xFFE53935).copy(alpha = 0.55f)
                    val numberStyle = TextStyle(color = Color(0xFF1565C0), fontSize = ((rowY(1) - rowY(0)) * 0.3f).toSp(), fontWeight = FontWeight.Bold)
                    for (r in 0 until grid.rows) for (c in 0 until grid.cols) {
                        val x0 = colX(c); val x1 = colX(c + 1); val y0 = rowY(r); val y1 = rowY(r + 1)
                        if (grid.isBlock(r, c)) drawRect(tint, Offset(x0, y0), Size(x1 - x0, y1 - y0))
                        val n = grid.numberAt(Cell(r, c))
                        if (n > 0) {
                            val layout = measurer.measure(n.toString(), numberStyle)
                            val x = if (grid.rightToLeft) x0 + (x1 - x0) * 0.08f else x1 - layout.size.width - (x1 - x0) * 0.08f
                            drawText(layout, topLeft = Offset(x, y1 - layout.size.height - (y1 - y0) * 0.04f))
                        }
                    }
                    for (i in 0..grid.cols) drawLine(Amber, Offset(colX(i), rowY(0)), Offset(colX(i), rowY(grid.rows)), 1.5.dp.toPx())
                    for (i in 0..grid.rows) drawLine(Amber, Offset(colX(0), rowY(i)), Offset(colX(grid.cols), rowY(i)), 1.5.dp.toPx())
                }
                if (focused) {
                    val c = cursor
                    drawRect(primary, Offset(colX(c.col), rowY(c.row)), Size(colX(c.col + 1) - colX(c.col), rowY(c.row + 1) - rowY(c.row)), style = Stroke(3.dp.toPx()))
                    drawRect(primary, style = Stroke(2.dp.toPx()))
                }
            }
        }
    }
}

