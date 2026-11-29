package dev.decryptic.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.runtime.produceState
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.unit.Dp
import dev.decryptic.model.Puzzle
import java.text.DateFormat
import java.util.Date
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.border
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.decryptic.R
import dev.decryptic.ui.theme.LocalIsTv

/** A clear ring around whatever has D-pad focus; Material's own focus tint is too faint on a TV. */
fun Modifier.focusRing(interaction: MutableInteractionSource, shape: Shape = RoundedCornerShape(12.dp)): Modifier = composed {
    val focused by interaction.collectIsFocusedAsState()
    if (focused) this.border(BorderStroke(3.dp, MaterialTheme.colorScheme.onSurface), shape) else this
}

/** Gives this element the D-pad focus when it first appears, so a TV remote can act right away. */
fun Modifier.initialFocus(): Modifier = composed {
    if (!LocalIsTv.current) return@composed this
    val requester = remember { FocusRequester() }
    LaunchedEffect(Unit) { runCatching { requester.requestFocus() } }
    this.focusRequester(requester)
}

@Composable
fun PrimaryButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, icon: ImageVector? = null, enabled: Boolean = true) {
    val interaction = remember { MutableInteractionSource() }
    Button(
        onClick = onClick,
        enabled = enabled,
        modifier = modifier.focusRing(interaction, RoundedCornerShape(50)),
        interactionSource = interaction,
        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 12.dp),
    ) {
        if (icon != null) {
            Icon(icon, contentDescription = null, modifier = Modifier.size(20.dp))
            Spacer(Modifier.width(8.dp))
        }
        Text(text, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
fun SecondaryButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, icon: ImageVector? = null, enabled: Boolean = true) {
    val interaction = remember { MutableInteractionSource() }
    OutlinedButton(
        onClick = onClick,
        enabled = enabled,
        modifier = modifier.focusRing(interaction, RoundedCornerShape(50)),
        interactionSource = interaction,
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
        colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.onSurface),
    ) {
        if (icon != null) {
            Icon(icon, contentDescription = null, modifier = Modifier.size(20.dp))
            Spacer(Modifier.width(8.dp))
        }
        Text(text, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
fun RingIconButton(icon: ImageVector, description: String, onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true) {
    val interaction = remember { MutableInteractionSource() }
    IconButton(
        onClick = onClick,
        enabled = enabled,
        modifier = modifier.focusRing(interaction, RoundedCornerShape(50)),
        interactionSource = interaction,
    ) {
        Icon(icon, contentDescription = description)
    }
}

/** Title row with an optional back arrow (hidden on TV, where the remote has a Back key). */
@Composable
fun TopBar(
    title: String,
    onBack: (() -> Unit)?,
    modifier: Modifier = Modifier,
    titleContent: (@Composable () -> Unit)? = null,
    actions: @Composable () -> Unit = {},
) {
    val tv = LocalIsTv.current
    Row(
        modifier.fillMaxWidth().height(if (tv) 56.dp else 56.dp).padding(horizontal = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (onBack != null && !tv) {
            RingIconButton(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.back), onBack)
        } else {
            Spacer(Modifier.width(12.dp))
        }
        if (titleContent != null) {
            Box(Modifier.weight(1f)) { titleContent() }
        } else {
            Text(
                title,
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
        }
        Row(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) { actions() }
    }
}

/** Screen-edge padding: TVs need a safe margin for overscan. */
@Composable
fun screenPadding(): PaddingValues =
    if (LocalIsTv.current) PaddingValues(horizontal = 40.dp, vertical = 20.dp) else PaddingValues(0.dp)

@Composable
fun Centered(modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    Box(modifier, contentAlignment = Alignment.Center) { content() }
}

/** Lays out clue text in the puzzle's own direction (numbers next to Hebrew text), whatever the app language. */
@Composable
fun PuzzleDirection(rightToLeft: Boolean, content: @Composable () -> Unit) {
    CompositionLocalProvider(LocalLayoutDirection provides if (rightToLeft) LayoutDirection.Rtl else LayoutDirection.Ltr) {
        content()
    }
}

fun puzzleDate(millis: Long): String = DateFormat.getDateInstance(DateFormat.MEDIUM).format(Date(millis))

/** The puzzle's name in words when it has one; otherwise its printed title as a picture, or the date. */
fun Puzzle.textTitle(): String = title.ifBlank { puzzleDate(createdAt) }

/**
 * The puzzle's name: the text title when there is one (typed, or read by Claude), otherwise the picture of
 * the title printed above the grid, otherwise the date.
 */
@Composable
fun PuzzleTitle(
    puzzle: Puzzle,
    loadTitleImage: suspend (Puzzle) -> ImageBitmap?,
    style: TextStyle,
    imageHeight: Dp,
    modifier: Modifier = Modifier,
) {
    val image by produceState<ImageBitmap?>(null, puzzle.id, puzzle.titleImageFile, puzzle.title) {
        value = if (puzzle.title.isBlank() && puzzle.titleImageFile != null) loadTitleImage(puzzle) else null
    }
    val picture = image
    if (puzzle.title.isBlank() && picture != null) {
        Image(
            picture,
            contentDescription = stringResource(R.string.printed_title),
            contentScale = ContentScale.Fit,
            alignment = Alignment.CenterStart,
            // Fit inside the space given (never wider), up to imageHeight tall, aligned to the start.
            modifier = modifier.fillMaxWidth().height(imageHeight),
        )
    } else {
        Text(
            puzzle.textTitle(),
            style = style.copy(textDirection = TextDirection.Content),
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = modifier,
        )
    }
}
