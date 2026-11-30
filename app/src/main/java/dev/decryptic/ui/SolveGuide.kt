package dev.decryptic.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import dev.decryptic.R
import dev.decryptic.ui.theme.LocalIsTv

/**
 * How to solve: shown once, the first time a puzzle is opened, and again from the "?" button. The steps
 * differ for a TV remote (OK, double OK, keyboard focus, Back) and for touch.
 */
@Composable
fun SolveGuide(onDismiss: () -> Unit) {
    val tv = LocalIsTv.current
    val steps = if (tv) {
        listOf(R.string.guide_tv_select, R.string.guide_tv_switch, R.string.guide_tv_type, R.string.guide_tv_back, R.string.guide_original, R.string.guide_more)
    } else {
        listOf(R.string.guide_select, R.string.guide_switch, R.string.guide_type, R.string.guide_original, R.string.guide_more)
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        modifier = Modifier.widthIn(max = 640.dp).testTag("guide"),
        title = { Text(stringResource(R.string.guide_title)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                steps.forEachIndexed { i, step ->
                    Row {
                        Text("${i + 1}.", fontWeight = FontWeight.Bold, modifier = Modifier.width(28.dp))
                        Text(stringResource(step), style = MaterialTheme.typography.bodyLarge)
                    }
                }
            }
        },
        confirmButton = { PrimaryButton(stringResource(R.string.guide_ok), onDismiss, Modifier.initialFocus()) },
    )
}
