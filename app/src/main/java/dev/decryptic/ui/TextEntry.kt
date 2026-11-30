package dev.decryptic.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import dev.decryptic.R

/** The language the text keyboard types in. Hebrew unless the user switches. */
enum class InputLanguage { HEBREW, ENGLISH }

private val DIGITS = "1234567890".map { it.toString() }

// Full Hebrew, final letters included (clue text is ordinary writing), in Israeli keyboard order.
private val HEBREW_TEXT_ROWS = listOf(
    listOf("ק", "ר", "א", "ט", "ו", "ן", "ם", "פ"),
    listOf("ש", "ד", "ג", "כ", "ע", "י", "ח", "ל", "ך", "ף"),
    listOf("ז", "ס", "ב", "ה", "נ", "מ", "צ", "ת", "ץ"),
)

private val ENGLISH_TEXT_ROWS = listOf(
    "qwertyuiop".map { it.toString() },
    "asdfghjkl".map { it.toString() },
    "zxcvbnm".map { it.toString() },
)

private val PUNCTUATION = listOf("(", ")", ",", ".", "?", "!", ":", "\"", "'", "-")

/**
 * A text keyboard for TV remotes (whose system keyboards often have no Hebrew and can't switch language):
 * Hebrew by default with final letters, digits and the punctuation clues use, plus a key to switch to
 * English (with shift for capitals).
 */
@Composable
fun TextKeyboard(
    language: InputLanguage,
    onLanguage: (InputLanguage) -> Unit,
    onText: (String) -> Unit,
    onBackspace: () -> Unit,
    modifier: Modifier = Modifier,
    keyHeight: Dp = 40.dp,
    firstKey: Modifier = Modifier,
) {
    var shift by remember { mutableStateOf(false) }
    val letters = if (language == InputLanguage.HEBREW) HEBREW_TEXT_ROWS else ENGLISH_TEXT_ROWS
    val space = stringResource(R.string.key_space)
    val backspace = stringResource(R.string.key_backspace)
    val switchTo = stringResource(if (language == InputLanguage.HEBREW) R.string.keyboard_to_english else R.string.keyboard_to_hebrew)
    fun type(s: String) {
        onText(if (shift) s.uppercase() else s)
        shift = false
    }
    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
        Column(modifier.fillMaxWidth().testTag("textKeyboard"), verticalArrangement = Arrangement.spacedBy(5.dp)) {
            KeyRow(keyHeight, units = DIGITS.size + 1.5f) {
                DIGITS.forEach { d -> KeyButton(d, d, Modifier.weight(1f)) { onText(d) } }
                KeyButton(KEY_BACKSPACE, backspace, Modifier.weight(1.5f), accent = true) { onBackspace() }
            }
            letters.forEachIndexed { i, row ->
                val withShift = i == 2 && language == InputLanguage.ENGLISH
                KeyRow(keyHeight, units = row.size + if (withShift) 1.5f else 0f) {
                    if (withShift) {
                        KeyButton("⇧", stringResource(R.string.key_shift), Modifier.weight(1.5f), accent = shift) { shift = !shift }
                    }
                    row.forEachIndexed { j, l ->
                        val label = if (shift) l.uppercase() else l
                        val m = if (i == 0 && j == 0) Modifier.weight(1f).then(firstKey) else Modifier.weight(1f)
                        KeyButton(label, label, m) { type(l) }
                    }
                }
            }
            Row(Modifier.fillMaxWidth().height(keyHeight), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                val other = if (language == InputLanguage.HEBREW) "EN" else "עב"
                KeyButton(other, switchTo, Modifier.weight(1.5f), accent = true) {
                    shift = false
                    onLanguage(if (language == InputLanguage.HEBREW) InputLanguage.ENGLISH else InputLanguage.HEBREW)
                }
                PUNCTUATION.forEach { p -> KeyButton(p, p, Modifier.weight(1f)) { onText(p) } }
                KeyButton("␣", space, Modifier.weight(2.5f)) { onText(" ") }
            }
        }
    }
}

// The digits row's width in key units; shorter rows are centred so every letter key has the same width.
private const val ROW_UNITS = 11.5f

@Composable
private fun KeyRow(height: Dp, units: Float, keys: @Composable RowScope.() -> Unit) {
    Row(Modifier.fillMaxWidth().height(height), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        val pad = (ROW_UNITS - units) / 2
        if (pad > 0f) Spacer(Modifier.weight(pad))
        keys()
        if (pad > 0f) Spacer(Modifier.weight(pad))
    }
}

/** One text field in a [TextEntryDialog]; fields share a row by [weight]. */
class TextFieldSpec(val label: String, val initial: String, val weight: Float = 1f)

/**
 * Edits one or more short texts with the built-in [TextKeyboard] (used on TV instead of the system
 * keyboard). Choose a field, type, then save. [picture], if given, is shown beside the title to copy from.
 */
@Composable
fun TextEntryDialog(
    title: String,
    fields: List<TextFieldSpec>,
    onSave: (List<String>) -> Unit,
    onDismiss: () -> Unit,
    picture: ImageBitmap? = null,
) {
    val values = remember { mutableStateListOf<String>().apply { addAll(fields.map { it.initial }) } }
    var active by remember { mutableIntStateOf(0) }
    var language by remember { mutableStateOf(InputLanguage.HEBREW) }
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(
            shape = RoundedCornerShape(20.dp),
            // Darker than the keys (surfaceContainerHigh) so they read as keys.
            color = MaterialTheme.colorScheme.surfaceContainer,
            modifier = Modifier.widthIn(max = 900.dp).fillMaxWidth(0.92f).testTag("textEntry"),
        ) {
            Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(20.dp)) {
                    Text(title, style = MaterialTheme.typography.titleLarge)
                    picture?.let { ClueImage(it, maxHeight = 72.dp, Modifier.weight(1f, fill = false)) }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    fields.forEachIndexed { i, field ->
                        EntryField(field.label, values[i], selected = i == active, tag = "field$i", Modifier.weight(field.weight)) { active = i }
                    }
                }
                TextKeyboard(
                    language = language,
                    onLanguage = { language = it },
                    onText = { values[active] = values[active] + it },
                    onBackspace = {
                        val v = values[active]
                        if (v.isNotEmpty()) values[active] = v.substring(0, v.offsetByCodePoints(v.length, -1))
                    },
                    firstKey = Modifier.initialFocus(),
                )
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    PrimaryButton(stringResource(R.string.save), { onSave(values.toList()) })
                    SecondaryButton(stringResource(R.string.cancel), onDismiss)
                }
            }
        }
    }
}

/** A field shown as a box (no system keyboard): select it with OK or a tap, then type on the keyboard. */
@Composable
private fun EntryField(label: String, value: String, selected: Boolean, tag: String, modifier: Modifier, onSelect: () -> Unit) {
    val interaction = remember { MutableInteractionSource() }
    val shape = RoundedCornerShape(10.dp)
    Column(modifier, verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(label, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Surface(
            onClick = onSelect,
            shape = shape,
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(if (selected) 2.dp else 1.dp, if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline),
            interactionSource = interaction,
            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).focusRing(interaction, shape).testTag(tag),
        ) {
            // The cursor is always at the end; text keeps its own direction (Hebrew right to left).
            Text(
                value + if (selected) "▏" else "",
                style = MaterialTheme.typography.titleMedium.copy(textDirection = TextDirection.Content),
                fontWeight = FontWeight.Medium,
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
            )
        }
    }
}
