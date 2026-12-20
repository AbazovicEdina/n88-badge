package dev.n88badge.app.ui.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.n88badge.app.R
import dev.n88badge.app.container
import dev.n88badge.app.data.Tape
import dev.n88badge.app.data.TapeColor
import dev.n88badge.app.ui.HandText
import dev.n88badge.app.ui.LocalNavigator
import dev.n88badge.app.ui.PaperScreen
import dev.n88badge.app.ui.ScreenHeader
import dev.n88badge.app.ui.SectionTitle
import dev.n88badge.app.ui.Swatches
import dev.n88badge.app.ui.TapedNote
import dev.n88badge.app.ui.TickMark
import dev.n88badge.app.ui.WashiTape
import dev.n88badge.app.ui.tapeColor
import dev.n88badge.app.ui.theme.N88
import kotlinx.coroutines.launch

/**
 * The washi tape on notes: a pattern and a colour. A note at the top shows the choice
 * right away; the chosen tile has a frame and a check mark.
 */
@Composable
fun TapeSettingsScreen() {
    val app = LocalContext.current.container
    val nav = LocalNavigator.current
    val tape by app.settings.tape.collectAsStateWithLifecycle(Tape.PLAIN)
    val color by app.settings.tapeColor.collectAsStateWithLifecycle(TapeColor.SAGE.ordinal)

    PaperScreen(top = { ScreenHeader(stringResource(R.string.tape), onBack = { nav.back() }) }) {
        TapedNote { HandText(stringResource(R.string.tape_preview)) }

        SectionTitle(stringResource(R.string.tape_pattern))
        Row(Modifier.fillMaxWidth().selectableGroup(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Tape.entries.forEach { t ->
                PatternTile(t, tapeColor(color), selected = t == tape, Modifier.weight(1f)) { app.scope.launch { app.settings.setTape(t) } }
            }
        }

        SectionTitle(stringResource(R.string.color))
        Swatches(TapeColor.entries.map { tapeColor(it) to stringResource(tapeColorLabel(it)) }, color) { c ->
            app.scope.launch { app.settings.setTapeColor(c) }
        }
    }
}

/** One pattern to choose: a piece of tape on paper and its name; the chosen one is framed and ticked. */
@Composable
private fun PatternTile(tape: Tape, color: Color, selected: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    val shape = MaterialTheme.shapes.medium
    Box(modifier) {
        Column(
            Modifier.fillMaxWidth().padding(top = 8.dp).clip(shape).background(N88.paper.card)
                .border(if (selected) 2.dp else 1.dp, if (selected) colors.onSurface else colors.outlineVariant, shape)
                .selectable(selected, role = Role.RadioButton, onClick = onClick)
                .padding(vertical = 14.dp, horizontal = 10.dp),
            horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            WashiTape(tape, color, Modifier.fillMaxWidth().height(20.dp))
            Text(
                stringResource(patternLabel(tape)),
                style = if (selected) MaterialTheme.typography.labelMedium else MaterialTheme.typography.bodyMedium,
                color = if (selected) colors.onSurface else colors.onSurfaceVariant, maxLines = 1, softWrap = false,
            )
        }
        if (selected) TickMark(Modifier.align(Alignment.TopEnd).offset(x = 7.dp))
    }
}
