package dev.decryptic.ui

import android.graphics.Bitmap
import androidx.compose.foundation.Image
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.height
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.unit.dp
import dev.decryptic.R
import dev.decryptic.claude.ClueReadResult
import dev.decryptic.model.Direction
import dev.decryptic.model.Entry

@Composable
fun CluesScreen(
    draft: Draft,
    hasApiKey: Boolean,
    onRead: () -> Unit,
    onReadDevice: () -> Unit,
    onEdit: (Entry, String, String) -> Unit,
    onTitle: (String) -> Unit,
    onSettings: () -> Unit,
    onFinish: () -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val grid = draft.grid ?: return
    var editing by remember { mutableStateOf<Entry?>(null) }
    val entries = grid.across + grid.down
    fun clueOf(e: Entry) = draft.clues.firstOrNull { it.number == e.number && it.direction == e.direction }

    Column(modifier.fillMaxSize().padding(screenPadding())) {
        TopBar(stringResource(R.string.clues_title), onBack) {
            PrimaryButton(stringResource(R.string.start_solving), onFinish, Modifier.initialFocus(), icon = Icons.Filled.Check)
        }
        LazyColumn(
            Modifier.fillMaxSize(),
            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            item { StatusCard(draft, hasApiKey, entries.size, onRead, onReadDevice, onSettings) }
            if (draft.titleRect != null) {
                item { PrintedTitle(draft) }
            }
            item {
                OutlinedTextField(
                    value = draft.title,
                    onValueChange = onTitle,
                    label = { Text(stringResource(R.string.puzzle_title)) },
                    placeholder = if (draft.titleRect != null) ({ Text(stringResource(R.string.puzzle_title_hint)) }) else null,
                    singleLine = true,
                    textStyle = MaterialTheme.typography.bodyLarge.copy(textDirection = TextDirection.Content),
                    modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp),
                )
            }
            items(entries, key = { "${it.number}${it.direction}" }) { e -> PuzzleDirection(draft.rightToLeft) { Column {
                if (e == entries.first() || (e.direction == Direction.DOWN && entries.getOrNull(entries.indexOf(e) - 1)?.direction == Direction.ACROSS)) {
                    Text(
                        stringResource(if (e.direction == Direction.ACROSS) R.string.across else R.string.down),
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.secondary,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(top = 8.dp, bottom = 2.dp),
                    )
                }
                val clue = clueOf(e)
                val interaction = remember { MutableInteractionSource() }
                val shape = RoundedCornerShape(10.dp)
                Surface(
                    onClick = { editing = e },
                    shape = shape,
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    interactionSource = interaction,
                    modifier = Modifier.fillMaxWidth().focusRing(interaction, shape),
                ) {
                    Row(Modifier.padding(horizontal = 12.dp, vertical = 10.dp), verticalAlignment = Alignment.Top) {
                        Text("${e.number}.", fontWeight = FontWeight.Bold, modifier = Modifier.width(34.dp))
                        Text(
                            clue?.let { c -> listOf(c.text, c.enumeration).filter { it.isNotBlank() }.joinToString(" ") }
                                ?: stringResource(R.string.add_clue, e.length),
                            style = MaterialTheme.typography.bodyLarge.copy(textDirection = TextDirection.Content),
                            modifier = Modifier.weight(1f).alpha(if (clue == null) 0.55f else 1f),
                        )
                    }
                }
            } } }
        }
    }

    editing?.let { e ->
        val clue = clueOf(e)
        EditClueDialog(
            title = entryLabel(e),
            initialText = clue?.text.orEmpty(),
            initialEnumeration = clue?.enumeration?.ifBlank { null } ?: "(${e.length})",
            onSave = { t, en -> onEdit(e, t, en); editing = null },
            onDismiss = { editing = null },
        )
    }
}

/** The title printed above the grid, as found in the picture; it names the puzzle unless a name is typed. */
@Composable
private fun PrintedTitle(draft: Draft) {
    val r = draft.titleRect ?: return
    val picture = remember(draft.bitmap, r) {
        Bitmap.createBitmap(draft.bitmap, r.left, r.top, r.width, r.height).asImageBitmap()
    }
    Column(Modifier.padding(top = 8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(stringResource(R.string.printed_title), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.secondary)
        Image(
            picture,
            contentDescription = stringResource(R.string.printed_title),
            contentScale = ContentScale.Fit,
            alignment = Alignment.CenterStart,
            modifier = Modifier.fillMaxWidth().height(56.dp),
        )
    }
}

@Composable
private fun StatusCard(draft: Draft, hasApiKey: Boolean, entryCount: Int, onRead: () -> Unit, onReadDevice: () -> Unit, onSettings: () -> Unit) {
    Surface(color = MaterialTheme.colorScheme.secondaryContainer, shape = RoundedCornerShape(14.dp), modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            when (val s = draft.clueStatus) {
                is ClueStatus.Reading -> Row(verticalAlignment = Alignment.CenterVertically) {
                    CircularProgressIndicator(Modifier.size(24.dp), strokeWidth = 3.dp)
                    Spacer(Modifier.width(12.dp))
                    Text(
                        stringResource(if (s.onDevice) R.string.reading_clues_device else R.string.reading_clues),
                        style = MaterialTheme.typography.bodyLarge,
                    )
                }
                is ClueStatus.Done -> {
                    Text(
                        stringResource(if (s.onDevice) R.string.read_result_device else R.string.read_result, draft.clues.size, entryCount),
                        style = MaterialTheme.typography.bodyLarge,
                        fontWeight = FontWeight.SemiBold,
                    )
                    if (s.notes.isNotBlank()) Text(s.notes, style = MaterialTheme.typography.bodyMedium.copy(textDirection = TextDirection.Content))
                    if (s.unmatched.isNotEmpty()) {
                        Text(
                            stringResource(R.string.unmatched_clues, s.unmatched.joinToString(", ") { c -> "${c.number}${if (c.direction == Direction.ACROSS) "→" else "↓"}" }),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.error,
                        )
                    }
                    Text(stringResource(if (s.onDevice) R.string.check_clues_device else R.string.check_clues), style = MaterialTheme.typography.bodyMedium)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        SecondaryButton(stringResource(R.string.read_again), if (s.onDevice) onReadDevice else onRead, icon = Icons.Filled.Refresh)
                        if (s.onDevice && hasApiKey) SecondaryButton(stringResource(R.string.read_clues), onRead)
                    }
                }
                is ClueStatus.Failed -> {
                    Text(stringResource(failureText(s.reason)), style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.error)
                    if (s.detail.isNotBlank()) Text(s.detail.take(300), style = MaterialTheme.typography.bodySmall)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        SecondaryButton(stringResource(R.string.try_again), if (s.onDevice) onReadDevice else onRead, icon = Icons.Filled.Refresh)
                        if (!s.onDevice) SecondaryButton(stringResource(R.string.read_on_device), onReadDevice)
                        if (s.reason == ClueReadResult.Reason.BAD_KEY || s.reason == ClueReadResult.Reason.NO_KEY) {
                            SecondaryButton(stringResource(R.string.settings), onSettings)
                        }
                    }
                }
                ClueStatus.Idle -> if (hasApiKey) {
                    Text(stringResource(R.string.clues_idle_both), style = MaterialTheme.typography.bodyLarge)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        PrimaryButton(stringResource(R.string.read_clues), onRead)
                        SecondaryButton(stringResource(R.string.read_on_device), onReadDevice)
                    }
                } else {
                    PrimaryButton(stringResource(R.string.read_on_device), onReadDevice)
                }
            }
        }
    }
}

private fun failureText(reason: ClueReadResult.Reason): Int = when (reason) {
    ClueReadResult.Reason.NO_KEY -> R.string.error_no_key
    ClueReadResult.Reason.BAD_KEY -> R.string.error_bad_key
    ClueReadResult.Reason.NO_ACCESS -> R.string.error_no_access
    ClueReadResult.Reason.RATE_LIMITED -> R.string.error_rate_limited
    ClueReadResult.Reason.NETWORK -> R.string.error_network
    ClueReadResult.Reason.REFUSED -> R.string.error_refused
    ClueReadResult.Reason.TRUNCATED -> R.string.error_truncated
    ClueReadResult.Reason.SERVER -> R.string.error_server
    ClueReadResult.Reason.UNREADABLE -> R.string.error_unreadable
    ClueReadResult.Reason.DEVICE_FAILED -> R.string.error_device
}
