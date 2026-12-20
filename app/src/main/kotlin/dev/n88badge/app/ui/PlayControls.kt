package dev.n88badge.app.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import dev.n88badge.app.R

/** "Von vorn" and play or pause: the same two buttons wherever something plays. */
@Composable
fun PlayControls(playing: Boolean, enabled: Boolean, canRestart: Boolean, onRestart: () -> Unit, onToggle: () -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        IconButton(
            onClick = onRestart, enabled = enabled && canRestart,
            colors = IconButtonDefaults.iconButtonColors(contentColor = MaterialTheme.colorScheme.primary),
        ) {
            Icon(AppIcons.FromStart, contentDescription = stringResource(R.string.video_restart))
        }
        TextButton(onClick = onToggle, enabled = enabled) {
            if (playing) PauseGlyph() else Icon(Icons.Filled.PlayArrow, contentDescription = null)
            Spacer(Modifier.width(8.dp))
            Text(stringResource(if (playing) R.string.video_pause else R.string.video_play), style = MaterialTheme.typography.labelLarge)
        }
    }
}

/** Two bars, the usual pause sign. */
@Composable
private fun PauseGlyph() {
    val color = LocalContentColor.current
    Canvas(Modifier.size(24.dp)) {
        val w = size.width * 0.18f
        val h = size.height * 0.56f
        val top = (size.height - h) / 2
        drawRect(color, Offset(size.width * 0.27f, top), Size(w, h))
        drawRect(color, Offset(size.width * 0.55f, top), Size(w, h))
    }
}
