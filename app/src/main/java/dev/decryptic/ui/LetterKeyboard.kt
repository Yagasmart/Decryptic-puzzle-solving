package dev.decryptic.ui

import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

// Israeli keyboard order without the final forms (ך ם ן ף ץ): the grid always takes the regular letter.
private val HEBREW_ROWS = listOf(
    listOf("ק", "ר", "א", "ט", "ו", "פ"),
    listOf("ש", "ד", "ג", "כ", "ע", "י", "ח", "ל"),
    listOf("ז", "ס", "ב", "ה", "נ", "מ", "צ", "ת"),
)

private val LATIN_ROWS = listOf(
    "QWERTYUIOP".map { it.toString() },
    "ASDFGHJKL".map { it.toString() },
    "ZXCVBNM".map { it.toString() },
)

/**
 * Lets the solve screen move D-pad focus onto the keyboard: to the key used last, or the first key.
 * Remember one per screen.
 */
class KeyboardFocus {
    internal val requesters = LinkedHashMap<String, FocusRequester>()
    internal var last: String? = null

    internal fun requesterFor(label: String) = requesters.getOrPut(label) { FocusRequester() }

    fun request() {
        val target = last?.let { requesters[it] } ?: requesters.values.firstOrNull() ?: return
        runCatching { target.requestFocus() }
    }
}

const val KEY_BACKSPACE = "⌫"
const val KEY_SWITCH = "⇄"

/**
 * An on-screen letter keyboard (Israeli layout for Hebrew puzzles, QWERTY otherwise). Built in so it
 * works the same with a touch screen and a TV remote, and never covers the grid like a system keyboard.
 */
@Composable
fun LetterKeyboard(
    hebrew: Boolean,
    onLetter: (String) -> Unit,
    onBackspace: () -> Unit,
    onSwitch: () -> Unit,
    modifier: Modifier = Modifier,
    keyHeight: Dp = 44.dp,
    backspaceLabel: String,
    switchLabel: String,
    focus: KeyboardFocus? = null,
) {
    val rows = if (hebrew) HEBREW_ROWS else LATIN_ROWS
    @Composable
    fun Key(label: String, description: String, modifier: Modifier, accent: Boolean = false, onClick: () -> Unit) {
        val m = if (focus == null) modifier else modifier
            .focusRequester(focus.requesterFor(label))
            .onFocusChanged { if (it.isFocused) focus.last = label }
        KeyButton(label, description, m, accent, onClick)
    }
    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
        Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            rows.forEachIndexed { i, row ->
                Row(Modifier.fillMaxWidth().height(keyHeight), horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                    // Hebrew: backspace top right as on a physical keyboard; the direction switch bottom right.
                    if (i == 2 && !hebrew) Key(KEY_SWITCH, switchLabel, Modifier.weight(1.5f), accent = true) { onSwitch() }
                    row.forEach { letter -> Key(letter, letter, Modifier.weight(1f)) { onLetter(letter) } }
                    if (i == 0) Key(KEY_BACKSPACE, backspaceLabel, Modifier.weight(1.5f), accent = true) { onBackspace() }
                    if (i == 2 && hebrew) Key(KEY_SWITCH, switchLabel, Modifier.weight(1.5f), accent = true) { onSwitch() }
                    if (i == 1 && !hebrew) Key(KEY_BACKSPACE, backspaceLabel, Modifier.weight(1.5f), accent = true) { onBackspace() }
                }
            }
        }
    }
}

@Composable
internal fun KeyButton(label: String, description: String, modifier: Modifier, accent: Boolean = false, onClick: () -> Unit) {
    val interaction = remember { MutableInteractionSource() }
    val shape = RoundedCornerShape(8.dp)
    Surface(
        onClick = onClick,
        modifier = modifier.fillMaxSize().focusRing(interaction, shape).semantics { contentDescription = description },
        shape = shape,
        color = if (accent) MaterialTheme.colorScheme.secondaryContainer else MaterialTheme.colorScheme.surfaceContainerHigh,
        contentColor = if (accent) MaterialTheme.colorScheme.onSecondaryContainer else MaterialTheme.colorScheme.onSurface,
        interactionSource = interaction,
        tonalElevation = 1.dp,
        shadowElevation = 0.dp,
        border = null,
    ) {
        Box(contentAlignment = Alignment.Center) {
            Text(label, fontSize = 20.sp, fontWeight = FontWeight.Medium, color = Color.Unspecified)
        }
    }
}
