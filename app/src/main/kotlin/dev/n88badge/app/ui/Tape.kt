package dev.n88badge.app.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.n88badge.app.data.Tape
import dev.n88badge.app.data.TapeColor
import dev.n88badge.app.data.isOwnColor
import dev.n88badge.app.ui.theme.HandFamily

private val Paper = Color(0xFFF5F1E8)

/** Washi tape lets a little of the paper shine through. */
private const val TAPE_ALPHA = 0.92f

/** The colours the tape comes in. */
fun tapeColor(color: TapeColor): Color = when (color) {
    TapeColor.SAGE -> Color(0xFF789487)
    TapeColor.SAND -> Color(0xFFC4B094)
    TapeColor.ROSE -> Color(0xFFD497AC)
    TapeColor.PLUM -> Color(0xFF633B54)
    TapeColor.SKY -> Color(0xFF8DAEC2)
    TapeColor.BUTTER -> Color(0xFFD9C27A)
}

/** [choice] is a [TapeColor] by its position or a mixed colour. */
fun tapeColor(choice: Int): Color = if (isOwnColor(choice)) Color(choice) else tapeColor(TapeColor.entries[choice.coerceIn(TapeColor.entries.indices)])

/** A strip of washi tape in [color] with torn ends: plain, striped or dotted. */
@Composable
fun WashiTape(tape: Tape, color: Color, modifier: Modifier = Modifier) {
    val base = color.copy(alpha = TAPE_ALPHA)
    Canvas(modifier) {
        val w = size.width
        val h = size.height
        // torn ends: the edge runs in and out twice over the height
        val tear = minOf(w * 0.03f, 3.dp.toPx())
        val strip = Path().apply {
            moveTo(0f, 0f); lineTo(w, 0f)
            lineTo(w - tear, h * 0.25f); lineTo(w, h * 0.5f); lineTo(w - tear, h * 0.75f); lineTo(w, h)
            lineTo(0f, h); lineTo(tear, h * 0.75f); lineTo(0f, h * 0.5f); lineTo(tear, h * 0.25f)
            close()
        }
        clipPath(strip) {
            drawRect(base)
            when (tape) {
                Tape.PLAIN -> Unit
                Tape.STRIPES -> {
                    val gap = 9.dp.toPx()
                    val lean = h * 0.58f
                    var x = -lean
                    while (x < w + lean) {
                        drawLine(Paper.copy(alpha = 0.26f), Offset(x, h + 1), Offset(x + lean, -1f), strokeWidth = 3.dp.toPx())
                        x += gap
                    }
                }
                Tape.DOTS -> {
                    // a staggered grid, centred on the strip; only whole dots, never cut by an edge
                    val r = 1.4.dp.toPx()
                    val margin = r + 2.dp.toPx()
                    val dx = 9.dp.toPx()
                    val dy = 6.dp.toPx()
                    val rows = ((h - 2 * margin) / dy).toInt().coerceAtLeast(0) + 1
                    val cols = ((w - 2 * margin - 2 * tear) / dx).toInt().coerceAtLeast(0) + 1
                    val y0 = (h - (rows - 1) * dy) / 2
                    val x0 = (w - (cols - 1) * dx) / 2
                    for (row in 0 until rows) {
                        // every other row sits between the dots of its neighbours
                        val shifted = row % 2 == 1
                        val n = if (shifted) cols - 1 else cols
                        for (col in 0 until n) {
                            drawCircle(Paper.copy(alpha = 0.95f), r, Offset(x0 + col * dx + if (shifted) dx / 2 else 0f, y0 + row * dy))
                        }
                    }
                }
            }
        }
    }
}

/** The washi tape chosen in the settings: pattern and colour (as in [tapeColor]). */
data class TapeStyle(val pattern: Tape = Tape.PLAIN, val color: Int = TapeColor.SAGE.ordinal)

val LocalTape = compositionLocalOf { TapeStyle() }

/** A piece of washi tape as chosen in the settings. */
@Composable
fun TapePiece(modifier: Modifier = Modifier) {
    val tape = LocalTape.current
    WashiTape(tape.pattern, tapeColor(tape.color), modifier)
}

/**
 * A paper note held by a piece of tape, for the badge on the start screen and for friendly words where
 * there is nothing to show yet. [onClick] makes the note itself a button.
 */
@Composable
fun TapedNote(modifier: Modifier = Modifier, onClick: (() -> Unit)? = null, content: @Composable ColumnScope.() -> Unit) {
    Box(modifier.fillMaxWidth().padding(top = 12.dp)) {
        Column(
            Modifier.fillMaxWidth().notePaper()
                .then(if (onClick != null) Modifier.clickable(role = Role.Button, onClick = onClick) else Modifier)
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
            content = content,
        )
        TapePiece(Modifier.align(Alignment.TopCenter).offset(y = (-9).dp).rotate(-5f).size(width = 84.dp, height = 21.dp))
    }
}

/** Handwriting, only for personal words: the badge's name and short notes. */
@Composable
fun HandText(text: String, modifier: Modifier = Modifier) {
    Text(
        text, fontFamily = HandFamily, fontWeight = FontWeight(650), fontSize = 27.sp, lineHeight = 31.sp,
        color = MaterialTheme.colorScheme.onSurface, modifier = modifier,
    )
}
