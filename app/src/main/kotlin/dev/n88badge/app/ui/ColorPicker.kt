package dev.n88badge.app.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.drag
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import dev.n88badge.app.R
import dev.n88badge.app.data.parseHex

/** The colours of the rainbow in a circle, starting and ending with red. */
internal val RAINBOW = (0..360 step 60).map { Color.hsv(it % 360f, 0.62f, 0.94f) }

/**
 * Mix any colour: the field sets how strong and how bright it is, the bar below its hue, and the code
 * takes a colour from elsewhere. [onDone] gets it as opaque ARGB.
 */
@Composable
fun ColorDialog(initial: Color, onDismiss: () -> Unit, onDone: (Int) -> Unit) {
    val start = remember { FloatArray(3).also { android.graphics.Color.colorToHSV(initial.toArgb(), it) } }
    var hue by remember { mutableFloatStateOf(start[0]) }
    var strength by remember { mutableFloatStateOf(start[1]) }
    var brightness by remember { mutableFloatStateOf(start[2]) }
    // while typing this is the typed code, also when it is not complete
    var code by remember { mutableStateOf(hexOf(initial.toArgb())) }
    val argb = parseHex(code)

    fun mix(h: Float = hue, s: Float = strength, b: Float = brightness) {
        hue = h.coerceIn(0f, 359.9f); strength = s.coerceIn(0f, 1f); brightness = b.coerceIn(0f, 1f)
        code = hexOf(Color.hsv(hue, strength, brightness).toArgb())
    }

    PaperDialog(
        onDismissRequest = onDismiss, title = stringResource(R.string.color_own),
        confirmButton = { TextButton({ argb?.let(onDone) }, enabled = argb != null) { Text(stringResource(R.string.use)) } },
        dismissButton = { TextButton(onDismiss) { Text(stringResource(R.string.cancel)) } },
    ) {
        Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            StrengthField(hue, strength, brightness) { s, b -> mix(s = s, b = b) }
            HueBar(hue) { mix(h = it) }
            Row(Modifier.padding(top = 4.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Box(
                    Modifier.size(48.dp).clip(CircleShape).background(Color.hsv(hue, strength, brightness))
                        .border(1.dp, MaterialTheme.colorScheme.onSurfaceVariant, CircleShape),
                )
                OutlinedTextField(
                    code,
                    onValueChange = { typed ->
                        code = typed.removePrefix("#").filter { it.isLetterOrDigit() }.take(6).uppercase()
                        parseHex(code)?.let { c ->
                            val hsv = FloatArray(3).also { android.graphics.Color.colorToHSV(c, it) }
                            hue = hsv[0]; strength = hsv[1]; brightness = hsv[2]
                        }
                    },
                    label = { Text(stringResource(R.string.color_code)) }, prefix = { Text("#") }, singleLine = true, isError = argb == null,
                    shape = MaterialTheme.shapes.small,
                    keyboardOptions = KeyboardOptions(KeyboardCapitalization.Characters, autoCorrectEnabled = false, keyboardType = KeyboardType.Ascii, imeAction = ImeAction.Done),
                    modifier = Modifier.weight(1f),
                )
            }
        }
    }
}

private fun hexOf(argb: Int) = "%06X".format(argb and 0xFFFFFF)

/** From left to right stronger, from bottom to top brighter. */
@Composable
private fun StrengthField(hue: Float, strength: Float, brightness: Float, onChange: (Float, Float) -> Unit) {
    val name = stringResource(R.string.color_strength)
    val steps = listOf(
        stringResource(R.string.color_stronger) to Offset(STEP, 0f), stringResource(R.string.color_paler) to Offset(-STEP, 0f),
        stringResource(R.string.color_brighter) to Offset(0f, STEP), stringResource(R.string.color_darker) to Offset(0f, -STEP),
    )
    Canvas(
        Modifier.fillMaxWidth().height(176.dp)
            .semantics {
                contentDescription = name
                customActions = steps.map { (label, by) -> CustomAccessibilityAction(label) { onChange(strength + by.x, brightness + by.y); true } }
            }
            .followFinger { x, y -> onChange(x, 1 - y) },
    ) {
        val r = CornerRadius(16.dp.toPx())
        drawRoundRect(Color.hsv(hue, 1f, 1f), cornerRadius = r)
        drawRoundRect(Brush.horizontalGradient(listOf(Color.White, Color.White.copy(alpha = 0f))), cornerRadius = r)
        drawRoundRect(Brush.verticalGradient(listOf(Color.Black.copy(alpha = 0f), Color.Black)), cornerRadius = r)
        val edge = 12.dp.toPx()
        knob(Offset((strength * size.width).coerceIn(edge, size.width - edge), ((1 - brightness) * size.height).coerceIn(edge, size.height - edge)), Color.hsv(hue, strength, brightness))
    }
}

@Composable
private fun HueBar(hue: Float, onChange: (Float) -> Unit) {
    val name = stringResource(R.string.color_hue)
    Canvas(
        Modifier.fillMaxWidth().height(48.dp)
            .semantics {
                contentDescription = name
                progressBarRangeInfo = ProgressBarRangeInfo(hue, 0f..360f)
                setProgress { onChange(it); true }
            }
            .followFinger { x, _ -> onChange(x * 360) },
    ) {
        val bar = 20.dp.toPx()
        val top = (size.height - bar) / 2
        drawRoundRect(
            Brush.horizontalGradient((0..360 step 30).map { Color.hsv(it % 360f, 1f, 1f) }), topLeft = Offset(0f, top),
            size = size.copy(height = bar), cornerRadius = CornerRadius(bar / 2),
        )
        val edge = 12.dp.toPx()
        knob(Offset((hue / 360 * size.width).coerceIn(edge, size.width - edge), size.height / 2), Color.hsv(hue, 1f, 1f))
    }
}

private const val STEP = 0.1f

/** Reports where the finger is, as a share of width and height, from the first touch on. */
private fun Modifier.followFinger(onMove: (Float, Float) -> Unit) = pointerInput(onMove) {
    awaitEachGesture {
        fun at(p: Offset) = onMove((p.x / size.width).coerceIn(0f, 1f), (p.y / size.height).coerceIn(0f, 1f))
        val down = awaitFirstDown()
        down.consume()
        at(down.position)
        drag(down.id) { it.consume(); at(it.position) }
    }
}

/** The handle: filled with its colour, white and dark rings stand out on every background. */
private fun DrawScope.knob(center: Offset, color: Color) {
    val r = 11.dp.toPx()
    drawCircle(color, r, center)
    drawCircle(Color.White, r - 1.5.dp.toPx(), center, style = Stroke(3.dp.toPx()))
    drawCircle(Color(0x99151C18), r, center, style = Stroke(1.dp.toPx()))
}
