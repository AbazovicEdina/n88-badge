package dev.n88badge.app.ui.gift

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.unit.Dp

/**
 * A wrapped present: kraft paper with a rose ribbon. Square on purpose, it is not a badge screen; it stands
 * in for the picture of a gift until it is unwrapped.
 */
@Composable
fun GiftBox(size: Dp, modifier: Modifier = Modifier) {
    Canvas(modifier.size(size)) {
        // drawn on a 100 × 100 grid
        scale(this.size.minDimension / 100f, pivot = Offset.Zero) {
            drawRoundRect(PAPER, Offset(10f, 22f), Size(80f, 70f), CornerRadius(10f))
            drawRoundRect(PAPER_EDGE, Offset(10f, 22f), Size(80f, 70f), CornerRadius(10f), style = Stroke(2f))
            drawRect(RIBBON, Offset(43f, 22f), Size(14f, 70f))
            drawRect(RIBBON, Offset(10f, 48f), Size(80f, 13f))
            val bow = Path().apply {
                moveTo(50f, 22f); cubicTo(38f, 4f, 22f, 8f, 28f, 18f); cubicTo(34f, 28f, 48f, 22f, 50f, 22f); close()
                moveTo(50f, 22f); cubicTo(62f, 4f, 78f, 8f, 72f, 18f); cubicTo(66f, 28f, 52f, 22f, 50f, 22f); close()
            }
            drawPath(bow, RIBBON)
            drawPath(bow, RIBBON_EDGE, style = Stroke(2f))
            drawCircle(RIBBON_EDGE, radius = 5f, center = Offset(50f, 22f))
        }
    }
}

// the palette's sand and rose, each with a darker edge; the same in light and dark mode, like paper
private val PAPER = Color(0xFFD6C9B6)
private val PAPER_EDGE = Color(0xFFB8A890)
private val RIBBON = Color(0xFFD9A9C6)
private val RIBBON_EDGE = Color(0xFFB9849F)
