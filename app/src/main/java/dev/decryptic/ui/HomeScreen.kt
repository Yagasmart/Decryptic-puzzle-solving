package dev.decryptic.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.decryptic.R
import dev.decryptic.model.Puzzle
import dev.decryptic.ui.theme.LocalGridColors
import dev.decryptic.ui.theme.LocalIsTv
import java.text.DateFormat
import java.util.Date

class HomeActions(
    val onPickImage: () -> Unit,
    val onBrowseFiles: () -> Unit,
    val onReceive: () -> Unit,
    val onSettings: () -> Unit,
    val onOpen: (Puzzle) -> Unit,
    val onDelete: (Puzzle) -> Unit,
)

@Composable
fun HomeScreen(puzzles: List<Puzzle>, hasApiKey: Boolean, actions: HomeActions, modifier: Modifier = Modifier) {
    val tv = LocalIsTv.current
    var confirmDelete by remember { mutableStateOf<Puzzle?>(null) }
    BoxWithConstraints(modifier.fillMaxSize().padding(screenPadding())) {
        val columns = when {
            maxWidth > 900.dp -> 3
            maxWidth > 560.dp -> 2
            else -> 1
        }
        LazyVerticalGrid(
            columns = GridCells.Fixed(columns),
            contentPadding = PaddingValues(start = 12.dp, end = 12.dp, bottom = 24.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier.fillMaxSize(),
        ) {
            item(span = { GridItemSpan(maxLineSpan) }) {
                TopBar(stringResource(R.string.app_name), onBack = null, modifier = Modifier.padding(top = 4.dp)) {
                    RingIconButton(Icons.Filled.Settings, stringResource(R.string.settings), actions.onSettings)
                }
            }
            item(span = { GridItemSpan(maxLineSpan) }) {
                Text(stringResource(R.string.home_intro), style = MaterialTheme.typography.bodyLarge, modifier = Modifier.padding(horizontal = 4.dp))
            }
            item(span = { GridItemSpan(maxLineSpan) }) {
                val buttons: List<@Composable (Modifier) -> Unit> = buildList {
                    val receive: @Composable (Modifier) -> Unit = { m -> PrimaryButton(stringResource(R.string.receive_from_phone), actions.onReceive, m, Icons.AutoMirrored.Filled.Send) }
                    val pick: @Composable (Modifier) -> Unit = { m ->
                        if (tv) SecondaryButton(stringResource(R.string.pick_image), actions.onPickImage, m, Icons.Filled.Add)
                        else PrimaryButton(stringResource(R.string.pick_image), actions.onPickImage, m, Icons.Filled.Add)
                    }
                    val files: @Composable (Modifier) -> Unit = { m -> SecondaryButton(stringResource(R.string.browse_files), actions.onBrowseFiles, m, Icons.AutoMirrored.Filled.List) }
                    if (tv) { add(receive); add(pick); add(files) } else { add(pick); add(files); add(receive) }
                }
                if (maxWidth > 560.dp) {
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.padding(vertical = 4.dp)) {
                        buttons.forEach { it(Modifier) }
                    }
                } else {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(vertical = 4.dp)) {
                        buttons.forEach { it(Modifier.fillMaxWidth()) }
                    }
                }
            }
            if (!hasApiKey) {
                item(span = { GridItemSpan(maxLineSpan) }) {
                    Surface(color = MaterialTheme.colorScheme.secondaryContainer, shape = RoundedCornerShape(14.dp)) {
                        Row(Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                stringResource(if (tv) R.string.no_key_hint_tv else R.string.no_key_hint),
                                style = MaterialTheme.typography.bodyMedium,
                                modifier = Modifier.weight(1f),
                            )
                            Spacer(Modifier.width(8.dp))
                            SecondaryButton(stringResource(R.string.settings), actions.onSettings)
                        }
                    }
                }
            }
            item(span = { GridItemSpan(maxLineSpan) }) {
                Text(
                    stringResource(R.string.your_puzzles),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.padding(top = 12.dp, start = 4.dp),
                )
            }
            if (puzzles.isEmpty()) {
                item(span = { GridItemSpan(maxLineSpan) }) {
                    Text(
                        stringResource(R.string.no_puzzles),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(4.dp),
                    )
                }
            }
            items(puzzles, key = { it.id }) { p ->
                PuzzleCard(p, onOpen = { actions.onOpen(p) }, onDelete = { confirmDelete = p })
            }
        }
    }
    confirmDelete?.let { p ->
        AlertDialog(
            onDismissRequest = { confirmDelete = null },
            title = { Text(stringResource(R.string.delete_title)) },
            text = { Text(stringResource(R.string.delete_message, p.title)) },
            confirmButton = { TextButton(onClick = { actions.onDelete(p); confirmDelete = null }) { Text(stringResource(R.string.delete)) } },
            dismissButton = { TextButton(onClick = { confirmDelete = null }) { Text(stringResource(R.string.cancel)) } },
        )
    }
}

@Composable
private fun PuzzleCard(p: Puzzle, onOpen: () -> Unit, onDelete: () -> Unit) {
    val interaction = remember { MutableInteractionSource() }
    val shape = RoundedCornerShape(16.dp)
    Row(verticalAlignment = Alignment.CenterVertically) {
        Surface(
            onClick = onOpen,
            shape = shape,
            color = MaterialTheme.colorScheme.surfaceContainer,
            interactionSource = interaction,
            modifier = Modifier.weight(1f).focusRing(interaction, shape),
        ) {
            Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                MiniGrid(p, Modifier.size(56.dp))
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text(
                        p.title,
                        style = MaterialTheme.typography.titleMedium.copy(textDirection = TextDirection.Content),
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    val progress = p.progress()
                    Text(
                        DateFormat.getDateInstance(DateFormat.MEDIUM).format(Date(p.updatedAt)) + " · " +
                            stringResource(R.string.percent_done, (progress * 100).toInt()),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(Modifier.height(6.dp))
                    LinearProgressIndicator(progress = { progress }, modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(4.dp)))
                }
            }
        }
        RingIconButton(Icons.Filled.Delete, stringResource(R.string.delete), onDelete)
    }
}

/** A thumbnail of the grid shape. */
@Composable
private fun MiniGrid(p: Puzzle, modifier: Modifier) {
    val colors = LocalGridColors.current
    Box(modifier, contentAlignment = Alignment.Center) {
        Canvas(Modifier.aspectRatio(p.cols / p.rows.toFloat()).fillMaxSize()) {
            val cw = size.width / p.cols
            val ch = size.height / p.rows
            drawRect(colors.paper)
            for (r in 0 until p.rows) for (c in 0 until p.cols) {
                val i = r * p.cols + c
                if (p.blocks.getOrElse(i) { false }) {
                    drawRect(colors.block, androidx.compose.ui.geometry.Offset(c * cw, r * ch), androidx.compose.ui.geometry.Size(cw, ch))
                } else if (p.letters.getOrElse(i) { "" }.isNotEmpty()) {
                    drawRect(colors.entry, androidx.compose.ui.geometry.Offset(c * cw, r * ch), androidx.compose.ui.geometry.Size(cw, ch))
                }
            }
        }
    }
}
