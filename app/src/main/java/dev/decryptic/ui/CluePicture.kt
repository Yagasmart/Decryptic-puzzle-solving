package dev.decryptic.ui

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import dev.decryptic.R
import dev.decryptic.model.ClueSpot
import kotlin.math.roundToInt
import androidx.compose.ui.graphics.Color as ComposeColor

/**
 * The part of the page where a clue is printed, with a small margin. A clue that runs over two columns
 * has its parts stacked, aligned to the reading side. Null when the spot is empty.
 */
fun cropClue(page: Bitmap, spot: ClueSpot, rightToLeft: Boolean): Bitmap? {
    val w = page.width
    val h = page.height
    val padX = (w * 0.008f).roundToInt()
    val padY = (h * 0.004f).roundToInt()
    val parts = spot.areas.mapNotNull { a ->
        val left = ((a.left * w).roundToInt() - padX).coerceIn(0, w)
        val right = ((a.right * w).roundToInt() + padX).coerceIn(0, w)
        val top = ((a.top * h).roundToInt() - padY).coerceIn(0, h)
        val bottom = ((a.bottom * h).roundToInt() + padY).coerceIn(0, h)
        if (right - left < 4 || bottom - top < 4) null else Bitmap.createBitmap(page, left, top, right - left, bottom - top)
    }
    if (parts.size <= 1) return parts.firstOrNull()
    val out = Bitmap.createBitmap(parts.maxOf { it.width }, parts.sumOf { it.height }, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(out)
    canvas.drawColor(Color.WHITE)
    var y = 0f
    for (p in parts) {
        canvas.drawBitmap(p, if (rightToLeft) (out.width - p.width).toFloat() else 0f, y, null)
        y += p.height
        p.recycle()
    }
    return out
}

/** A clue as printed: scaled to the width available, but no taller than [maxHeight]. */
@Composable
fun ClueImage(image: ImageBitmap, maxHeight: Dp, modifier: Modifier = Modifier) {
    Image(
        image,
        contentDescription = stringResource(R.string.original_clue_description),
        contentScale = ContentScale.Fit,
        modifier = modifier
            .heightIn(max = maxHeight)
            .aspectRatio(image.width / image.height.toFloat())
            .clip(RoundedCornerShape(6.dp))
            .background(ComposeColor.White)
            .testTag("clueImage"),
    )
}

/** Switches the clue bar between the clue as read and the clue as printed in the picture. */
@Composable
fun OriginalClueToggle(showing: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val interaction = remember { MutableInteractionSource() }
    val shape = RoundedCornerShape(50)
    val content = LocalContentColor.current
    Surface(
        onClick = onClick,
        shape = shape,
        color = if (showing) MaterialTheme.colorScheme.primary else ComposeColor.Transparent,
        contentColor = if (showing) MaterialTheme.colorScheme.onPrimary else content,
        border = if (showing) null else BorderStroke(1.dp, content.copy(alpha = 0.6f)),
        interactionSource = interaction,
        modifier = modifier.focusRing(interaction, shape).semantics { selected = showing }.testTag("originalClue"),
    ) {
        Text(
            stringResource(R.string.original_clue),
            style = MaterialTheme.typography.labelLarge,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp),
        )
    }
}
