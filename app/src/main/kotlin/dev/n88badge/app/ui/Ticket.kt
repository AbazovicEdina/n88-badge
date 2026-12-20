package dev.n88badge.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.PathOperation
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.intl.LocaleList
import androidx.compose.ui.text.style.Hyphens
import androidx.compose.ui.text.style.LineBreak
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import dev.n88badge.app.R
import dev.n88badge.app.data.OnBadge
import dev.n88badge.app.data.Playlist
import dev.n88badge.app.ui.theme.N88

private val NOTCH = 6.5.dp

/** A paper ticket: rounded, with a half circle punched out at both ends of the tear-off line at [tear]. */
private class TicketShape(private val tear: Dp) : Shape {
    override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density): Outline = with(density) {
        val x = if (layoutDirection == LayoutDirection.Ltr) tear.toPx() else size.width - tear.toPx()
        val r = NOTCH.toPx()
        val paper = Path().apply { addRoundRect(RoundRect(0f, 0f, size.width, size.height, CornerRadius(16.dp.toPx()))) }
        val holes = Path().apply {
            addOval(Rect(Offset(x, 0f), r))
            addOval(Rect(Offset(x, size.height), r))
        }
        Outline.Generic(Path().apply { op(paper, holes, PathOperation.Difference) })
    }
}

/**
 * A playlist as a ticket: the stub (kraft paper or the playlist's colour) holds its round cover, the
 * body its name and facts, always at the same place. A line under them tells whether it is on the badge.
 */
@Composable
fun Ticket(stub: Color, title: String, meta: String, status: OnBadge, onClick: () -> Unit, cover: @Composable (Dp) -> Unit) {
    // on a narrow phone or with large text the stub gives some of its room to the words
    val tight = LocalConfiguration.current.screenWidthDp / LocalDensity.current.fontScale < 330
    val tear = if (tight) 76.dp else 100.dp
    val shape = remember(tear) { TicketShape(tear) }
    val line = MaterialTheme.colorScheme.onSurfaceVariant
    Row(
        // intrinsic height lets the stub grow with a two-line title
        Modifier.fillMaxWidth().height(IntrinsicSize.Min).heightIn(min = 108.dp)
            .paperShadow(shape).clip(shape).background(N88.paper.card)
            .clickable(role = Role.Button, onClick = onClick)
            .drawWithCache {
                val x = tear.toPx()
                val gap = NOTCH.toPx() + 3.dp.toPx()
                val dashes = PathEffect.dashPathEffect(floatArrayOf(4.dp.toPx(), 3.dp.toPx()))
                onDrawWithContent {
                    drawContent()
                    drawLine(line, Offset(x, gap), Offset(x, size.height - gap), strokeWidth = 1.5.dp.toPx(), pathEffect = dashes)
                }
            }
            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, shape),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.width(tear).fillMaxHeight().background(stub), contentAlignment = Alignment.Center) { cover(if (tight) 56.dp else 74.dp) }
        Column(
            Modifier.weight(1f).padding(start = 16.dp, end = 4.dp, top = 12.dp, bottom = 12.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Text(title, style = MaterialTheme.typography.titleLarge.copy(hyphens = Hyphens.Auto, lineBreak = LineBreak.Paragraph, localeList = LocaleList("de")), maxLines = 2, overflow = TextOverflow.Ellipsis)
            Text(meta, color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium)
            OnBadgeMark(status)
        }
        Icon(AppIcons.Next, contentDescription = null, tint = line, modifier = Modifier.padding(end = 10.dp).size(24.dp))
    }
}

/** What is in a playlist: "4 Fotos · 1 Video"; only the kinds that are there. */
@Composable
fun contentsLabel(p: Playlist): String = listOfNotNull(
    p.photos.takeIf { it > 0 }?.let { pluralStringResource(R.plurals.photos, it, it) },
    p.videos.takeIf { it > 0 }?.let { pluralStringResource(R.plurals.videos, it, it) },
).joinToString(" · ")

/** Contents and length: "4 Fotos · 40 Sek."; a single photo has no length. */
@Composable
fun summaryLabel(p: Playlist): String = if (p.isStill) contentsLabel(p) else contentsLabel(p) + " · " + formatLength(p.totalMs)

/** "Auf dem Badge", or in plum "Geändert" when the clip there is an older state. Nothing when it is not there. */
@Composable
fun OnBadgeMark(status: OnBadge) {
    if (status == OnBadge.NO) return
    val changed = status == OnBadge.CHANGED
    val color = if (changed) N88.paper.ring else MaterialTheme.colorScheme.onSurface
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
        Icon(if (changed) AppIcons.Edit else AppIcons.Check, contentDescription = null, tint = color, modifier = Modifier.size(18.dp))
        Text(stringResource(if (changed) R.string.on_badge_changed else R.string.on_badge), color = color, style = MaterialTheme.typography.labelMedium)
    }
}
