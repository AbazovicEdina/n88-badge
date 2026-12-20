package dev.n88badge.app.ui.welcome

import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.vector.PathParser

/**
 * Seoul at night as a wide picture: the same hills, tower and roofs as the badge's round one. Drawn 360
 * units wide. The city stands on the lower edge; a taller picture gets more sky. In the [dark] theme the
 * sky is plum, so the status bar stays readable, and the roofs run into the page.
 */
@Composable
fun SeoulPanorama(modifier: Modifier, dark: Boolean) {
    Canvas(modifier.clipToBounds()) {
        drawRect(if (dark) Plum else Rose)
        val k = size.width / 360f
        val height = size.height / k
        scale(k, pivot = Offset.Zero) {
            drawCircle(Paper, radius = 36f, center = Offset(92f, maxOf(52f, height - 192f)))
            star(160f, height - 234f, 1.3f)
            star(312f, height - 198f, 1.1f)
            star(34f, height - 240f, 0.9f)
            star(206f, height - 174f, 0.8f)
            translate(top = height - GROUND) {
                drawPath(Far, Sage)
                drawPath(Near, Forest)
                translate(250f - 65f * 2.1f, 64f - 53f * 2.1f + 4f) { scale(2.1f, pivot = Offset.Zero) { drawPath(Tower, Night) } }
                drawPath(Roofs, Night)
                Windows.forEach { drawCircle(Sand, radius = 2f, center = it) }
            }
        }
    }
}

private fun DrawScope.star(x: Float, y: Float, size: Float) =
    translate(x, y) { scale(size, pivot = Offset.Zero) { drawPath(Star, Paper) } }

private val Rose = Color(0xFFD9A9C6)
private val Plum = Color(0xFF633B54)
private val Paper = Color(0xFFF5F1E8)
private val Sage = Color(0xFF789487)
private val Forest = Color(0xFF33483D)
private val Night = Color(0xFF151C18)
private val Sand = Color(0xFFD6C9B6)

/** The shapes below stand on this line. */
private const val GROUND = 180f

private fun path(data: String): Path = PathParser().parsePathString(data).toPath()
private val Star = path("M0-6Q0 0 5 0Q0 0 0 6Q0 0-5 0Q0 0 0-6")
private val Far = path("M0 76Q80 30 160 84T360 60V180H0Z")
private val Near = path("M0 110Q90 124 190 76Q262 40 360 102V180H0Z")
private val Tower = path("M61 53L64 32H61L60 27H63L64 23H65V11H66V23H67L68 27H71L70 32H67L69 53Z")
private val Roofs = path(
    "M0 142H26V124H48V150H66V114H92V140H128V128H150V152H186V122H206V136H236V146H262V110H284V134H318V120H340V144H360V180H0Z",
)
private val Windows = listOf(
    Offset(34f, 134f), Offset(74f, 126f), Offset(82f, 138f), Offset(138f, 138f),
    Offset(194f, 134f), Offset(270f, 122f), Offset(276f, 136f), Offset(328f, 132f),
)
