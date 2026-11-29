package dev.decryptic.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.runtime.CompositionLocalProvider
import dev.decryptic.R
import dev.decryptic.imaging.NormRect
import dev.decryptic.ui.theme.Amber
import dev.decryptic.ui.theme.LocalIsTv
import kotlin.math.abs
import kotlin.math.min
import kotlin.math.roundToInt

private enum class Edge { NONE, TOP, RIGHT, BOTTOM, LEFT }

@Composable
fun CropScreen(
    draft: Draft,
    busy: Boolean,
    onCrop: (NormRect) -> Unit,
    onNextCandidate: () -> Unit,
    onDetect: () -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val tv = LocalIsTv.current
    Column(modifier.fillMaxSize().padding(screenPadding())) {
        TopBar(stringResource(R.string.crop_title), onBack)
        BoxWithConstraints(Modifier.fillMaxSize()) {
            val wide = maxWidth > maxHeight
            val controls: @Composable (Modifier) -> Unit = { m ->
                Column(m, verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        stringResource(if (tv) R.string.crop_hint_tv else R.string.crop_hint),
                        style = MaterialTheme.typography.bodyMedium,
                    )
                    if (draft.candidates.isEmpty()) {
                        Text(stringResource(R.string.crop_no_grid_found), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
                    }
                    val buttons: @Composable () -> Unit = {
                        PrimaryButton(stringResource(R.string.detect_grid), onDetect, Modifier.initialFocus(), icon = Icons.Filled.Check, enabled = !busy)
                        if (draft.candidates.size > 1) {
                            SecondaryButton(
                                stringResource(R.string.next_candidate, draft.candidateIndex + 1, draft.candidates.size),
                                onNextCandidate,
                                icon = Icons.Filled.Refresh,
                            )
                        }
                        SecondaryButton(stringResource(R.string.whole_picture), { onCrop(NormRect(0.01f, 0.01f, 0.99f, 0.99f)) })
                    }
                    if (wide) {
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) { buttons() }
                    } else {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { buttons() }
                    }
                    if (busy) CircularProgressIndicator()
                }
            }
            if (wide) {
                Row(Modifier.fillMaxSize().padding(8.dp), horizontalArrangement = Arrangement.spacedBy(20.dp)) {
                    CropArea(draft, onCrop, Modifier.weight(1f).fillMaxHeight())
                    controls(Modifier.width(300.dp))
                }
            } else {
                Column(Modifier.fillMaxSize().padding(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    CropArea(draft, onCrop, Modifier.weight(1f).fillMaxWidth())
                    controls(Modifier.fillMaxWidth())
                }
            }
        }
    }
}

@Composable
private fun CropArea(draft: Draft, onCrop: (NormRect) -> Unit, modifier: Modifier) {
    val image = remember(draft.bitmap) { draft.bitmap.asImageBitmap() }
    val crop by rememberUpdatedState(draft.crop)
    val onCropLatest by rememberUpdatedState(onCrop)
    var activeEdge by remember { mutableStateOf(Edge.NONE) }
    var focused by remember { mutableStateOf(false) }
    var dragMode by remember { mutableIntStateOf(0) }
    val handle = with(LocalDensity.current) { 28.dp.toPx() }
    val colorPrimary = MaterialTheme.colorScheme.primary

    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
        BoxWithConstraints(modifier, contentAlignment = Alignment.Center) {
            val density = LocalDensity.current
            val boxW = with(density) { maxWidth.toPx() }
            val boxH = with(density) { maxHeight.toPx() }
            val scale = min(boxW / image.width, boxH / image.height)
            val dispW = image.width * scale
            val dispH = image.height * scale
            val ox = (boxW - dispW) / 2f
            val oy = (boxH - dispH) / 2f

            fun toScreen(r: NormRect) = Rect(ox + r.left * dispW, oy + r.top * dispH, ox + r.right * dispW, oy + r.bottom * dispH)

            Canvas(
                Modifier
                    .fillMaxSize()
                    .onFocusChanged { focused = it.isFocused; if (!it.isFocused) activeEdge = Edge.NONE }
                    .onKeyEvent { e ->
                        if (e.type != KeyEventType.KeyDown) return@onKeyEvent false
                        val repeat = e.nativeKeyEvent.repeatCount
                        val step = 0.003f * (1 + min(repeat, 12) / 2)
                        when (e.key) {
                            Key.DirectionCenter, Key.Enter, Key.NumPadEnter -> {
                                if (repeat == 0) activeEdge = Edge.entries[(activeEdge.ordinal + 1) % Edge.entries.size]
                                true
                            }
                            Key.DirectionUp, Key.DirectionDown, Key.DirectionLeft, Key.DirectionRight -> {
                                if (activeEdge == Edge.NONE) return@onKeyEvent false
                                val dx = when (e.key) { Key.DirectionLeft -> -step; Key.DirectionRight -> step; else -> 0f }
                                val dy = when (e.key) { Key.DirectionUp -> -step; Key.DirectionDown -> step; else -> 0f }
                                val c = crop
                                onCropLatest(
                                    when (activeEdge) {
                                        Edge.TOP -> c.copy(top = c.top + dy)
                                        Edge.BOTTOM -> c.copy(bottom = c.bottom + dy)
                                        Edge.LEFT -> c.copy(left = c.left + dx)
                                        Edge.RIGHT -> c.copy(right = c.right + dx)
                                        Edge.NONE -> c
                                    },
                                )
                                true
                            }
                            else -> false
                        }
                    }
                    .focusable()
                    .pointerInput(dispW, dispH) {
                        detectDragGestures(
                            onDragStart = { p ->
                                val r = toScreen(crop)
                                val nearL = abs(p.x - r.left) < handle
                                val nearR = abs(p.x - r.right) < handle
                                val nearT = abs(p.y - r.top) < handle
                                val nearB = abs(p.y - r.bottom) < handle
                                // Bit flags: 1 left, 2 top, 4 right, 8 bottom; 16 = move the whole frame.
                                dragMode = (if (nearL) 1 else 0) or (if (nearT) 2 else 0) or (if (nearR) 4 else 0) or (if (nearB) 8 else 0)
                                if (dragMode == 0) dragMode = if (r.contains(p)) 16 else 0
                            },
                            onDrag = { change, amount ->
                                change.consume()
                                val dx = amount.x / dispW
                                val dy = amount.y / dispH
                                val c = crop
                                val next = if (dragMode == 16) {
                                    val mx = dx.coerceIn(-c.left, 1f - c.right)
                                    val my = dy.coerceIn(-c.top, 1f - c.bottom)
                                    NormRect(c.left + mx, c.top + my, c.right + mx, c.bottom + my)
                                } else {
                                    NormRect(
                                        if (dragMode and 1 != 0) c.left + dx else c.left,
                                        if (dragMode and 2 != 0) c.top + dy else c.top,
                                        if (dragMode and 4 != 0) c.right + dx else c.right,
                                        if (dragMode and 8 != 0) c.bottom + dy else c.bottom,
                                    )
                                }
                                if (dragMode != 0) onCropLatest(next)
                            },
                        )
                    },
            ) {
                drawImage(
                    image,
                    srcOffset = IntOffset.Zero,
                    srcSize = IntSize(image.width, image.height),
                    dstOffset = IntOffset(ox.roundToInt(), oy.roundToInt()),
                    dstSize = IntSize(dispW.roundToInt(), dispH.roundToInt()),
                )
                val r = toScreen(crop)
                val dim = Color.Black.copy(alpha = 0.55f)
                drawRect(dim, Offset(ox, oy), Size(dispW, r.top - oy))
                drawRect(dim, Offset(ox, r.bottom), Size(dispW, oy + dispH - r.bottom))
                drawRect(dim, Offset(ox, r.top), Size(r.left - ox, r.height))
                drawRect(dim, Offset(r.right, r.top), Size(ox + dispW - r.right, r.height))
                val stroke = 2.dp.toPx()
                drawRect(Amber, r.topLeft, r.size, style = Stroke(stroke))
                val hs = 10.dp.toPx()
                for (corner in listOf(r.topLeft, r.topRight, r.bottomLeft, r.bottomRight)) {
                    drawRect(Amber, Offset(corner.x - hs / 2, corner.y - hs / 2), Size(hs, hs))
                }
                val edgeStroke = 6.dp.toPx()
                when (activeEdge) {
                    Edge.TOP -> drawLine(colorPrimary, r.topLeft, r.topRight, edgeStroke)
                    Edge.BOTTOM -> drawLine(colorPrimary, r.bottomLeft, r.bottomRight, edgeStroke)
                    Edge.LEFT -> drawLine(colorPrimary, r.topLeft, r.bottomLeft, edgeStroke)
                    Edge.RIGHT -> drawLine(colorPrimary, r.topRight, r.bottomRight, edgeStroke)
                    Edge.NONE -> Unit
                }
                if (focused) drawRect(colorPrimary, style = Stroke(3.dp.toPx()))
            }
        }
    }
}
