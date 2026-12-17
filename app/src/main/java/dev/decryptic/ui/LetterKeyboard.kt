package dev.decryptic.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.border
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.decryptic.R

/** What a key on the solve keyboard does. */
sealed interface SolveKey {
    data class Letter(val letter: String) : SolveKey
    data object Backspace : SolveKey
    /** Across ⇄ down. */
    data object Switch : SolveKey
    /** Show the selected clue as printed in the picture (a toggle). */
    data object Printed : SolveKey
    /** The whole page. */
    data object Page : SolveKey
    /** Fix the selected clue's text. */
    data object Fix : SolveKey
    /** How to solve. */
    data object Guide : SolveKey
    /** TV: between viewing (the arrows move in the grid) and typing (the arrows move on the keyboard). */
    data object Mode : SolveKey
}

/** How wide a key is, relative to a letter key. */
val SolveKey.weight: Float
    get() = when (this) {
        is SolveKey.Letter -> 1f
        SolveKey.Backspace, SolveKey.Switch -> 1.5f
        SolveKey.Printed, SolveKey.Mode -> 2.4f
        SolveKey.Page, SolveKey.Fix, SolveKey.Guide -> 1.4f
    }

/** A key's place on the keyboard: its row, and its index in that row. */
data class KeyPos(val row: Int, val col: Int)

/** Where [key] is in [rows], if it's there. */
fun keyPos(rows: List<List<SolveKey>>, key: SolveKey): KeyPos? {
    rows.forEachIndexed { r, row -> row.indexOf(key).takeIf { it >= 0 }?.let { return KeyPos(r, it) } }
    return null
}

/**
 * The key an arrow leads to from [from]: the next one along the row (left or right), or the key in the
 * row above or below whose middle is nearest on screen, since rows share the width by the keys' weights.
 * At the keyboard's edge it stays put.
 */
fun neighbour(rows: List<List<SolveKey>>, from: KeyPos, dRow: Int, dCol: Int): KeyPos {
    if (dCol != 0) return KeyPos(from.row, (from.col + dCol).coerceIn(0, rows[from.row].lastIndex))
    val target = from.row + dRow
    if (target !in rows.indices) return from
    fun centres(row: List<SolveKey>): List<Float> {
        val total = row.sumOf { it.weight.toDouble() }.toFloat()
        var start = 0f
        return row.map { k -> ((start + k.weight / 2) / total).also { start += k.weight } }
    }
    val x = centres(rows[from.row])[from.col]
    val col = centres(rows[target]).withIndex().minBy { (_, c) -> kotlin.math.abs(c - x) }.index
    return KeyPos(target, col)
}

// Israeli keyboard order without the final forms (ך ם ן ף ץ): the grid always takes the regular letter.
private val HEBREW_ROWS = listOf("קראטופ", "שדגכעיחל", "זסבהנמצת")
private val LATIN_ROWS = listOf("QWERTYUIOP", "ASDFGHJKL", "ZXCVBNM")

/**
 * The solve keyboard's keys, row by row in screen order (left to right, whatever the reading direction):
 * the letters with ⌫ and ⇄ where a physical keyboard has them, then a row of tools. [hasPicture]: the
 * puzzle's picture was kept, so the picture keys are there. [modeKey]: a TV, which switches between
 * viewing and typing.
 */
fun solveKeyRows(hebrew: Boolean, hasPicture: Boolean, modeKey: Boolean = false): List<List<SolveKey>> {
    val letters = (if (hebrew) HEBREW_ROWS else LATIN_ROWS).map { row -> row.map { SolveKey.Letter(it.toString()) } }
    val tools = listOfNotNull(
        SolveKey.Mode.takeIf { modeKey },
        SolveKey.Printed.takeIf { hasPicture },
        SolveKey.Page.takeIf { hasPicture },
        SolveKey.Fix,
        SolveKey.Guide,
    )
    return if (hebrew) {
        // Hebrew: backspace top right as on a physical keyboard; the direction switch bottom right.
        listOf(letters[0] + SolveKey.Backspace, letters[1], letters[2] + SolveKey.Switch, tools)
    } else {
        listOf(letters[0], letters[1] + SolveKey.Backspace, listOf(SolveKey.Switch) + letters[2], tools)
    }
}

/**
 * The on-screen keyboard for solving (Israeli layout for Hebrew puzzles, QWERTY otherwise), with the
 * picture, fix and help keys. Built in so it works the same with a touch screen and a TV remote, and
 * never covers the grid like a system keyboard.
 *
 * On a TV the keys take no focus of their own: the keyboard as a whole keeps it, and [highlighted] is
 * the key OK presses (drawn with the focus ring). While viewing ([typing] false) the arrows move in the
 * grid, so the letters are dimmed and OK presses the mode key.
 */
@Composable
fun LetterKeyboard(
    rows: List<List<SolveKey>>,
    onKey: (SolveKey) -> Unit,
    modifier: Modifier = Modifier,
    keyHeight: Dp = 44.dp,
    highlighted: SolveKey? = null,
    /** The clue is shown as printed: the [SolveKey.Printed] key shows as on. */
    printedOn: Boolean = false,
    typing: Boolean = true,
) {
    val keysFocusable = highlighted == null
    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
        Column(modifier.fillMaxWidth().testTag("keyboard"), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            rows.forEach { row ->
                Row(Modifier.fillMaxWidth().height(keyHeight), horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                    row.forEach { key ->
                        val spec = key.spec(printedOn, typing)
                        val dim = !typing && key != SolveKey.Mode
                        KeyButton(
                            label = spec.label,
                            description = spec.description,
                            modifier = Modifier.weight(key.weight)
                                .then(spec.tag?.let { Modifier.testTag(it) } ?: Modifier)
                                .then(if (dim) Modifier.alpha(0.45f) else Modifier),
                            accent = spec.accent,
                            icon = spec.icon,
                            highlighted = key == highlighted,
                            focusable = keysFocusable,
                        ) { onKey(key) }
                    }
                }
            }
        }
    }
}

private class KeySpec(
    val label: String,
    val description: String,
    val accent: Boolean = false,
    val icon: ImageVector? = null,
    val tag: String? = null,
)

@Composable
private fun SolveKey.spec(printedOn: Boolean, typing: Boolean): KeySpec = when (this) {
    is SolveKey.Letter -> KeySpec(letter, letter)
    SolveKey.Backspace -> KeySpec(KEY_BACKSPACE, stringResource(R.string.key_backspace), accent = true)
    SolveKey.Switch -> KeySpec(KEY_SWITCH, stringResource(R.string.key_switch), accent = true)
    SolveKey.Printed -> KeySpec(
        stringResource(R.string.original_clue), stringResource(R.string.original_clue_description),
        accent = printedOn, tag = "key-printed",
    )
    SolveKey.Page -> KeySpec("", stringResource(R.string.show_picture), icon = Icons.Filled.Search, tag = "key-page")
    SolveKey.Fix -> KeySpec("", stringResource(R.string.edit_clue), icon = Icons.Filled.Edit, tag = "key-fix")
    SolveKey.Guide -> KeySpec("", stringResource(R.string.guide_title), icon = Icons.Filled.Info, tag = "key-guide")
    // Labelled with what it switches to; stands out while viewing, where OK presses it.
    SolveKey.Mode -> if (typing) {
        KeySpec(stringResource(R.string.mode_view), stringResource(R.string.mode_view_description), tag = "key-mode")
    } else {
        KeySpec(stringResource(R.string.mode_type), stringResource(R.string.mode_type_description), accent = true, tag = "key-mode")
    }
}

const val KEY_BACKSPACE = "⌫"
const val KEY_SWITCH = "⇄"

/**
 * One key. [highlighted]: the key a TV remote's OK would press, ringed like focus. [focusable] false
 * when the keyboard as a whole holds the focus (on a TV), so the keys never take it from it.
 */
@Composable
internal fun KeyButton(
    label: String,
    description: String,
    modifier: Modifier,
    accent: Boolean = false,
    icon: ImageVector? = null,
    highlighted: Boolean = false,
    focusable: Boolean = true,
    onClick: () -> Unit,
) {
    val interaction = remember { MutableInteractionSource() }
    val shape = RoundedCornerShape(8.dp)
    val ring = if (highlighted) Modifier.border(BorderStroke(3.dp, MaterialTheme.colorScheme.onSurface), shape) else Modifier
    Surface(
        onClick = onClick,
        modifier = modifier
            .fillMaxSize()
            .then(if (focusable) Modifier.focusRing(interaction, shape) else Modifier.focusProperties { canFocus = false })
            .then(ring)
            .semantics {
                contentDescription = description
                if (highlighted) selected = true
            },
        shape = shape,
        color = if (accent) MaterialTheme.colorScheme.secondaryContainer else MaterialTheme.colorScheme.surfaceContainerHigh,
        contentColor = if (accent) MaterialTheme.colorScheme.onSecondaryContainer else MaterialTheme.colorScheme.onSurface,
        interactionSource = interaction,
        tonalElevation = 1.dp,
        shadowElevation = 0.dp,
        border = null,
    ) {
        Box(contentAlignment = Alignment.Center) {
            if (icon != null) {
                Icon(icon, contentDescription = null, modifier = Modifier.size(22.dp))
            } else {
                Text(
                    label,
                    fontSize = if (label.length > 2) 16.sp else 20.sp,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1,
                    color = Color.Unspecified,
                )
            }
        }
    }
}
