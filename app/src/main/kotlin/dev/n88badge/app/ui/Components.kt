package dev.n88badge.app.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FloatingActionButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.ProvideTextStyle
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.IntrinsicMeasurable
import androidx.compose.ui.layout.IntrinsicMeasureScope
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.Measurable
import androidx.compose.ui.layout.MeasurePolicy
import androidx.compose.ui.layout.MeasureResult
import androidx.compose.ui.layout.MeasureScope
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.constrainHeight
import androidx.compose.ui.unit.constrainWidth
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.DialogProperties
import dev.n88badge.app.R
import dev.n88badge.app.data.Ink
import dev.n88badge.app.data.isOwnColor
import dev.n88badge.app.ui.theme.ButtonShape
import dev.n88badge.app.ui.theme.N88
import dev.n88badge.app.ui.theme.Space
import dev.n88badge.app.ui.theme.inkOn

/** A short line under a title or a section. */
@Composable
fun Hint(text: String, modifier: Modifier = Modifier, textAlign: TextAlign? = null) {
    Text(text, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = modifier, textAlign = textAlign)
}

/** Title of a section inside a screen. */
@Composable
fun SectionTitle(text: String, modifier: Modifier = Modifier) {
    Text(
        text, style = MaterialTheme.typography.titleLarge,
        modifier = modifier.padding(top = Space.section - Space.item).semantics { heading() },
    )
}

// ---------------------------------------------------------------- buttons

/** The one filled button of a screen, in the accent colour. */
@Composable
fun PrimaryButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true, icon: ImageVector? = null) {
    val paper = N88.paper
    Button(
        onClick, modifier.fillMaxWidth().heightIn(min = 54.dp), enabled = enabled, shape = ButtonShape,
        border = BorderStroke(1.5.dp, if (enabled) paper.actionEdge else Color.Transparent),
        colors = ButtonDefaults.buttonColors(
            containerColor = paper.action, contentColor = paper.onAction,
            disabledContainerColor = paper.track, disabledContentColor = MaterialTheme.colorScheme.onSurfaceVariant,
        ),
        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 12.dp),
    ) { ButtonLabel(text, icon) }
}

/** Outlined in plum: the second action next to the filled button. */
@Composable
fun GhostButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true, icon: ImageVector? = null, minHeight: Dp = 54.dp) {
    val color = if (enabled) N88.paper.ring else MaterialTheme.colorScheme.onSurfaceVariant
    OutlinedButton(
        onClick, modifier.fillMaxWidth().heightIn(min = minHeight), enabled = enabled, shape = ButtonShape,
        border = BorderStroke(1.5.dp, color),
        colors = ButtonDefaults.outlinedButtonColors(contentColor = color, disabledContentColor = color),
        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 12.dp),
    ) { ButtonLabel(text, icon) }
}

@Composable
private fun ButtonLabel(text: String, icon: ImageVector?) {
    if (icon != null) {
        Icon(icon, contentDescription = null, modifier = Modifier.size(24.dp))
        Spacer(Modifier.width(8.dp))
    }
    Text(text, style = MaterialTheme.typography.labelLarge, textAlign = TextAlign.Center)
}

/** A filled button that is only an icon, for the header. */
@Composable
fun PrimaryIconButton(icon: ImageVector, label: String, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val paper = N88.paper
    Box(
        modifier.size(48.dp).clip(MaterialTheme.shapes.medium).background(paper.action)
            .border(1.5.dp, paper.actionEdge, MaterialTheme.shapes.medium)
            .clickable(role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) { Icon(icon, contentDescription = label, tint = paper.onAction) }
}

/** The main action of a list, hovering over its lower right corner in reach of the thumb. */
@Composable
fun FloatingButton(text: String, icon: ImageVector, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val paper = N88.paper
    val shape = MaterialTheme.shapes.large
    ExtendedFloatingActionButton(
        onClick, modifier.border(1.5.dp, paper.actionEdge, shape), shape = shape, containerColor = paper.action, contentColor = paper.onAction,
        elevation = FloatingActionButtonDefaults.elevation(defaultElevation = 4.dp, pressedElevation = 2.dp, focusedElevation = 4.dp, hoveredElevation = 6.dp),
    ) { ButtonLabel(text, icon) }
}

/** A quiet text button, centred, for secondary actions under the main button. */
@Composable
fun QuietButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true) {
    Box(modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
        TextButton(onClick, enabled = enabled, contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp)) {
            Text(text, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

/**
 * Two things next to each other while both fit on one line, else one below the other. [first] keeps
 * its own width; [second] takes the rest, or with [fill] false also only its own width, at the right.
 */
@Composable
fun FitRow(modifier: Modifier = Modifier, gap: Dp = 12.dp, fill: Boolean = true, first: @Composable () -> Unit, second: @Composable () -> Unit) {
    Layout(
        content = { Box(propagateMinConstraints = true) { first() }; Box(propagateMinConstraints = true) { second() } },
        modifier = modifier,
    ) { (a, b), c ->
        val wa = a.maxIntrinsicWidth(c.maxHeight)
        val wb = b.maxIntrinsicWidth(c.maxHeight)
        // one of them may be empty
        val g = if (wa == 0 || wb == 0) 0 else gap.roundToPx()
        val loose = c.copy(minWidth = 0, minHeight = 0)
        if (wa + g + wb <= c.maxWidth) {
            val left = a.measure(loose.copy(maxWidth = wa))
            val rest = c.maxWidth - wa - g
            val right = b.measure(if (fill) loose.copy(minWidth = rest, maxWidth = rest) else loose.copy(maxWidth = rest))
            val h = maxOf(left.height, right.height, c.minHeight)
            layout(c.maxWidth, h) {
                left.placeRelative(0, (h - left.height) / 2)
                right.placeRelative(c.maxWidth - right.width, (h - right.height) / 2)
            }
        } else {
            val upper = a.measure(loose)
            val lower = b.measure(if (fill) loose.copy(minWidth = c.maxWidth) else loose)
            val between = 8.dp.roundToPx()
            layout(c.maxWidth, maxOf(upper.height + between + lower.height, c.minHeight)) {
                upper.placeRelative(0, 0)
                lower.placeRelative(0, upper.height + between)
            }
        }
    }
}

// ---------------------------------------------------------------- surfaces

/** Raised paper card with a fine line. */
@Composable
fun PaperCard(
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
    padding: Dp = Space.card,
    content: @Composable ColumnScope.() -> Unit,
) {
    val shape = MaterialTheme.shapes.large
    Column(
        modifier.fillMaxWidth().paperShadow(shape).clip(shape).background(N88.paper.card)
            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, shape)
            .then(if (onClick != null) Modifier.clickable(role = Role.Button, onClick = onClick) else Modifier)
            .padding(padding),
        verticalArrangement = Arrangement.spacedBy(8.dp),
        content = content,
    )
}

/** The sheet that the taped note and the storage block are written on. */
@Composable
fun Modifier.notePaper(): Modifier =
    paperShadow(ButtonShape).clip(ButtonShape).background(N88.paper.note).border(1.dp, MaterialTheme.colorScheme.outlineVariant, ButtonShape)

/** The light shadow of a sheet of paper. */
fun Modifier.paperShadow(shape: Shape): Modifier =
    shadow(2.dp, shape, clip = false, ambientColor = Color(0x66151C18), spotColor = Color(0x66151C18))

/** Paper for facts about storage. */
@Composable
fun NotePanel(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    Column(
        modifier.fillMaxWidth().notePaper().padding(Space.card),
        verticalArrangement = Arrangement.spacedBy(8.dp),
        content = content,
    )
}

/** Fine line between rows; only decoration, the rows are also apart by their spacing. */
@Composable
fun RowDivider(modifier: Modifier = Modifier) = HorizontalDivider(modifier, color = MaterialTheme.colorScheme.outlineVariant)

/**
 * A row of a list: something in front, a name with a fact below, something at the end. Grows with the
 * text size. The caller adds what a tap does through [modifier].
 */
@Composable
fun ListRow(
    title: String,
    meta: String?,
    modifier: Modifier = Modifier,
    metaColor: Color = MaterialTheme.colorScheme.onSurfaceVariant,
    leading: (@Composable () -> Unit)? = null,
    trailing: (@Composable () -> Unit)? = null,
) {
    Row(
        modifier.fillMaxWidth().heightIn(min = 76.dp).padding(vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        leading?.invoke()
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Text(title, style = MaterialTheme.typography.bodyLarge, maxLines = 2, overflow = TextOverflow.Ellipsis)
            if (meta != null) Text(meta, style = MaterialTheme.typography.bodyMedium, color = metaColor)
        }
        trailing?.invoke()
    }
}

/** Arrow at the end of rows that lead somewhere. */
@Composable
fun RowArrow() = Icon(AppIcons.Next, contentDescription = null, tint = MaterialTheme.colorScheme.onSurface)

/** The box of a row that can be checked; the row itself is the touch area. */
@Composable
fun CheckMark(checked: Boolean, enabled: Boolean = true) {
    val paper = N88.paper
    val shape = RoundedCornerShape(6.dp)
    val line = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = if (enabled) 1f else 0.45f)
    Box(
        Modifier.size(22.dp).clip(shape)
            .then(if (checked) Modifier.background(paper.action).border(1.5.dp, paper.actionEdge, shape) else Modifier.border(2.dp, line, shape)),
        contentAlignment = Alignment.Center,
    ) { if (checked) Icon(AppIcons.Check, contentDescription = null, tint = paper.onAction, modifier = Modifier.size(18.dp)) }
}

/**
 * For a text button at the end of a card: its touch area may reach into the card's lower padding, so the
 * space below its words is not twice as large as elsewhere.
 */
fun Modifier.lastInCard(): Modifier = layout { measurable, constraints ->
    val button = measurable.measure(constraints)
    layout(button.width, (button.height - 12.dp.roundToPx()).coerceAtLeast(0)) { button.placeRelative(0, 0) }
}

/** The icon of a row without a card, under the icons of the header. */
val ROW_ICON_INSET = 8.dp

/** The round check mark at the corner of the chosen tile. */
@Composable
fun TickMark(modifier: Modifier = Modifier) {
    val paper = N88.paper
    Box(
        modifier.size(22.dp).clip(CircleShape).background(paper.action).border(1.5.dp, paper.actionEdge, CircleShape),
        contentAlignment = Alignment.Center,
    ) { Icon(AppIcons.Check, contentDescription = null, tint = paper.onAction, modifier = Modifier.size(14.dp)) }
}

/** A question or a small form on top of the screen. */
@Composable
fun PaperDialog(
    onDismissRequest: () -> Unit,
    title: String,
    confirmButton: @Composable () -> Unit,
    dismissButton: (@Composable () -> Unit)? = null,
    text: @Composable () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismissRequest,
        title = { Text(title) },
        text = {
            CompositionLocalProvider(LocalContentColor provides MaterialTheme.colorScheme.onSurface) {
                ProvideTextStyle(MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Medium)) { text() }
            }
        },
        confirmButton = confirmButton,
        dismissButton = dismissButton,
        // with the platform's own width, a text field inside makes the window measure itself over and over
        properties = DialogProperties(usePlatformDefaultWidth = false),
        modifier = Modifier.padding(horizontal = Space.edge).widthIn(min = 280.dp, max = 352.dp),
    )
}

/** One line of the ⋯ menu. */
@Composable
fun MenuRow(icon: ImageVector, text: String, color: Color = MaterialTheme.colorScheme.onSurface, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 8.dp).clip(MaterialTheme.shapes.small)
            .clickable(role = Role.Button, onClick = onClick).heightIn(min = 52.dp).padding(horizontal = 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Icon(icon, contentDescription = null, tint = color, modifier = Modifier.size(22.dp))
        Text(text, style = MaterialTheme.typography.bodyLarge, color = color)
    }
}

// ---------------------------------------------------------------- choices

/** Touch area of one swatch, and how much of it lies around the circle on each side. */
private val SWATCH_CELL = 48.dp
private val SWATCH_EDGE = 10.dp

/**
 * Swatches on one line, or on even lines where they do not fit on one. The circles line up with the text
 * around them: the outer touch areas reach past the row on both sides and take no room in it.
 */
private object SwatchLines : MeasurePolicy {
    private fun Density.perLine(count: Int, width: Int): Int {
        val fit = ((width.toLong() + 2 * SWATCH_EDGE.roundToPx()) / SWATCH_CELL.roundToPx()).toInt().coerceAtLeast(1)
        val lines = (count + fit - 1) / fit
        return (count + lines - 1) / lines
    }

    private fun Density.widthOf(count: Int) = count * SWATCH_CELL.roundToPx() - 2 * SWATCH_EDGE.roundToPx()

    private fun Density.heightOf(count: Int, width: Int): Int {
        val n = perLine(count, width)
        return (count + n - 1) / n * SWATCH_CELL.roundToPx()
    }

    override fun MeasureScope.measure(measurables: List<Measurable>, constraints: Constraints): MeasureResult {
        val cell = SWATCH_CELL.roundToPx()
        val edge = SWATCH_EDGE.roundToPx()
        val swatches = measurables.map { it.measure(Constraints.fixed(cell, cell)) }
        val n = perLine(swatches.size, constraints.maxWidth)
        return layout(constraints.constrainWidth(widthOf(n)), constraints.constrainHeight(heightOf(swatches.size, constraints.maxWidth))) {
            swatches.forEachIndexed { i, s -> s.placeRelative(i % n * cell - edge, i / n * cell) }
        }
    }

    override fun IntrinsicMeasureScope.maxIntrinsicWidth(measurables: List<IntrinsicMeasurable>, height: Int) = widthOf(measurables.size)
    override fun IntrinsicMeasureScope.minIntrinsicWidth(measurables: List<IntrinsicMeasurable>, height: Int) = widthOf(1)
    override fun IntrinsicMeasureScope.maxIntrinsicHeight(measurables: List<IntrinsicMeasurable>, width: Int) = heightOf(measurables.size, width)
    override fun IntrinsicMeasureScope.minIntrinsicHeight(measurables: List<IntrinsicMeasurable>, width: Int) = heightOf(measurables.size, width)
}

/**
 * Round colour choices: the given ones and, at the end, an own colour to mix. [selected] and what
 * [onSelect] gets are a position in [colors] or a mixed colour (see [isOwnColor]). The chosen one has a
 * ring and a check mark, all have a name for TalkBack. [drawn] puts a picture on a swatch.
 */
@Composable
fun Swatches(
    colors: List<Pair<Color, String>>,
    selected: Int,
    modifier: Modifier = Modifier,
    drawn: @Composable BoxScope.(Int) -> Unit = {},
    onSelect: (Int) -> Unit,
) {
    var mixing by remember { mutableStateOf(false) }
    val own = isOwnColor(selected)
    Layout(
        content = {
            colors.forEachIndexed { i, (color, name) ->
                Swatch(color, name, chosen = i == selected, onClick = { onSelect(i) }) { drawn(i) }
            }
            Swatch(
                if (own) Color(selected) else Color.Transparent, stringResource(R.string.color_own), chosen = own, onClick = { mixing = true },
                // the rainbow tells that this one can become any colour
                rim = Brush.sweepGradient(RAINBOW),
            ) { if (!own) Icon(AppIcons.Add, contentDescription = null, tint = MaterialTheme.colorScheme.onSurface, modifier = Modifier.size(18.dp)) }
        },
        modifier = modifier.selectableGroup(), measurePolicy = SwatchLines,
    )
    if (mixing) {
        ColorDialog(if (own) Color(selected) else colors[selected].first, onDismiss = { mixing = false }) { mixing = false; onSelect(it) }
    }
}

@Composable
private fun Swatch(color: Color, name: String, chosen: Boolean, onClick: () -> Unit, rim: Brush? = null, content: @Composable BoxScope.() -> Unit) {
    Box(
        Modifier.size(SWATCH_CELL).clip(CircleShape)
            .selectable(chosen, role = Role.RadioButton, onClick = onClick)
            .semantics { contentDescription = name },
        contentAlignment = Alignment.Center,
    ) {
        if (chosen) Box(Modifier.size(38.dp).border(2.dp, MaterialTheme.colorScheme.onSurface, CircleShape))
        Box(
            Modifier.size(28.dp).clip(CircleShape).background(color)
                .then(if (rim != null) Modifier.border(if (chosen) 2.5.dp else 3.5.dp, rim, CircleShape) else Modifier.border(1.dp, MaterialTheme.colorScheme.onSurfaceVariant, CircleShape)),
            contentAlignment = Alignment.Center,
        ) {
            content()
            if (chosen) Icon(AppIcons.Check, contentDescription = null, tint = inkOn(color, Ink.AUTO), modifier = Modifier.size(if (rim != null) 16.dp else 20.dp))
        }
    }
}

/** Two or three choices side by side, with or without icons. Large text puts the icon above the word. */
@Composable
fun Segmented(options: List<String>, selected: Int, icons: List<ImageVector>? = null, onSelect: (Int) -> Unit) {
    val paper = N88.paper
    val inner = RoundedCornerShape(14.dp)
    val stacked = LocalDensity.current.fontScale > 1.15f
    Row(
        Modifier.fillMaxWidth().clip(ButtonShape).background(paper.track).padding(4.dp).height(IntrinsicSize.Min).selectableGroup(),
    ) {
        options.forEachIndexed { i, text ->
            val on = i == selected
            val color = if (on) paper.onAction else MaterialTheme.colorScheme.onSurface
            Box(
                Modifier.weight(1f).fillMaxHeight().heightIn(min = 48.dp).clip(inner)
                    .then(if (on) Modifier.background(paper.action).border(1.5.dp, paper.actionEdge, inner) else Modifier)
                    .selectable(on, role = Role.RadioButton, onClick = { onSelect(i) })
                    .padding(horizontal = 4.dp, vertical = 6.dp),
                contentAlignment = Alignment.Center,
            ) {
                val icon: @Composable () -> Unit = { icons?.let { Icon(it[i], contentDescription = null, tint = color, modifier = Modifier.size(20.dp)) } }
                val label: @Composable () -> Unit = {
                    // a long word gets smaller with large text instead of breaking in the middle
                    Text(
                        text, textAlign = TextAlign.Center, style = MaterialTheme.typography.labelLarge, color = color, maxLines = 1, softWrap = false,
                        autoSize = TextAutoSize.StepBased(minFontSize = 10.sp, maxFontSize = 15.sp, stepSize = 0.5.sp),
                    )
                }
                if (stacked) Column(horizontalAlignment = Alignment.CenterHorizontally) { icon(); label() }
                else Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) { icon(); label() }
            }
        }
    }
}

/** How much of the available space something takes; plum when it does not fit. Also there while nothing does. */
@Composable
fun SpaceBar(fraction: Float, fits: Boolean, modifier: Modifier = Modifier) {
    val paper = N88.paper
    Box(modifier.fillMaxWidth().height(12.dp).clip(CircleShape).background(paper.groove)) {
        if (fraction > 0f) {
            Box(
                Modifier.fillMaxWidth(fraction.coerceIn(0.04f, 1f)).fillMaxHeight().clip(CircleShape)
                    .background(if (fits) paper.action else paper.ring)
                    .border(1.dp, if (fits) paper.actionEdge else Color.Transparent, CircleShape),
            )
        }
    }
}

/** − value + */
@Composable
fun Stepper(label: String, onLess: () -> Unit, onMore: () -> Unit, canLess: Boolean, canMore: Boolean, lessLabel: String, moreLabel: String) {
    val shape = MaterialTheme.shapes.medium
    Row(Modifier.clip(shape).background(N88.paper.track), verticalAlignment = Alignment.CenterVertically) {
        TextButton(onLess, enabled = canLess, modifier = Modifier.size(48.dp)) {
            Text("−", style = MaterialTheme.typography.titleLarge, modifier = Modifier.semantics { contentDescription = lessLabel })
        }
        Text(label, style = MaterialTheme.typography.titleSmall, modifier = Modifier.widthIn(min = 60.dp), textAlign = TextAlign.Center)
        TextButton(onMore, enabled = canMore, modifier = Modifier.size(48.dp)) {
            Text("+", style = MaterialTheme.typography.titleLarge, modifier = Modifier.semantics { contentDescription = moreLabel })
        }
    }
}

/** Faint squared paper, used behind the editors and the welcome screen. */
@Composable
fun Modifier.paperGrid(): Modifier {
    val grid = N88.paper.grid
    return drawBehind {
        val step = 16.dp.toPx()
        var x = 0f
        while (x < size.width) { drawLine(grid, Offset(x, 0f), Offset(x, size.height), 1f); x += step }
        var y = 0f
        while (y < size.height) { drawLine(grid, Offset(0f, y), Offset(size.width, y), 1f); y += step }
    }
}
