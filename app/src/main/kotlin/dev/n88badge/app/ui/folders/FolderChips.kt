package dev.n88badge.app.ui.folders

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.indication
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.n88badge.app.R
import dev.n88badge.app.data.FolderEntity
import dev.n88badge.app.ui.AppIcons
import dev.n88badge.app.ui.theme.N88

/** In the chips: every playlist, whatever folder it is in. */
const val ALL_FOLDERS = -1L

/**
 * Chips to show a folder: "Alle" and the folders, on one line, then a fine line and a plus for a new one.
 * When not all fit, "Mehr" opens the full list ([onMore]), only an arrow where space is tight; the plus
 * and the chosen folder are always in sight. A long press on a folder edits it.
 */
@Composable
fun FolderChips(
    folders: List<FolderEntity>,
    selected: Long,
    onSelect: (Long) -> Unit,
    onEdit: (FolderEntity) -> Unit,
    onNew: () -> Unit,
    onMore: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val density = LocalDensity.current
    val measurer = rememberTextMeasurer()
    val plain = MaterialTheme.typography.labelSmall
    val strong = MaterialTheme.typography.labelMedium
    val allLabel = stringResource(R.string.folder_all)
    val moreLabel = stringResource(R.string.folder_more)
    BoxWithConstraints(modifier.fillMaxWidth()) {
        val width = constraints.maxWidth
        // worked out before drawing, so folders out of sight do not exist for TalkBack either
        val (row, short) = remember(folders, selected, width, density, plain, strong) {
            with(density) {
                fun chip(text: String, chosen: Boolean = false, icon: Boolean = false): Int {
                    val words = measurer.measure(text, if (chosen) strong else plain, maxLines = 1).size.width
                    return words + (CHIP_PADDING * 2 + if (chosen || icon) CHIP_ICON + CHIP_ICON_GAP else 0.dp).roundToPx() + 1
                }
                val all = chip(allLabel, chosen = selected == ALL_FOLDERS)
                val more = chip(moreLabel, icon = true)
                val new = NEW_WIDTH.roundToPx()
                val gap = CHIP_GAP.roundToPx()
                val short = width - all - more - new - 3 * gap < ROOMY_CHIP.roundToPx()
                foldersInSight(
                    names = folders.map { chip(it.name, chosen = it.id == selected) }, chosen = folders.indexOfFirst { it.id == selected },
                    all = all, more = if (short) (CHIP_PADDING * 2 + CHIP_ICON).roundToPx() else more, new = new,
                    gap = gap, width = width, least = LEAST_CHIP.roundToPx(),
                ) to short
            }
        }
        val limit = Modifier.widthIn(max = with(density) { row.longest.toDp() })
        FlowRow(Modifier.selectableGroup(), horizontalArrangement = Arrangement.spacedBy(CHIP_GAP)) {
            Chip(allLabel, chosen = selected == ALL_FOLDERS, onClick = { onSelect(ALL_FOLDERS) })
            row.shown.forEach { i ->
                val f = folders[i]
                Chip(f.name, limit, chosen = selected == f.id, onClick = { onSelect(f.id) }, onLongClick = { onEdit(f) }, longClickLabel = stringResource(R.string.folder_edit))
            }
            if (row.shown.size < folders.size) {
                Chip(if (short) "" else moreLabel, end = Icons.Rounded.KeyboardArrowDown, label = stringResource(R.string.folder_more_label), onClick = onMore)
            }
            Row(Modifier.width(NEW_WIDTH), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.padding(start = 4.dp).size(width = 1.dp, height = 22.dp).background(MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f)))
                IconButton(onClick = onNew, modifier = Modifier.size(48.dp)) {
                    Icon(AppIcons.Add, contentDescription = stringResource(R.string.folder_new_title), tint = MaterialTheme.colorScheme.onSurface)
                }
            }
        }
    }
}

private val CHIP_GAP = 8.dp
private val CHIP_PADDING = 13.dp
private val CHIP_ICON = 18.dp
private val CHIP_ICON_GAP = 4.dp

/** The fine line and the plus after it. */
private val NEW_WIDTH = 53.dp

/** A chip narrower than this would no longer say which folder it is. */
private val LEAST_CHIP = 84.dp

/** Where less than this is left for a folder, "Mehr" becomes an arrow. */
private val ROOMY_CHIP = 110.dp

/** Folders to show, as positions, and how wide one chip may get. */
internal data class FolderRow(val shown: List<Int>, val longest: Int)

/** The line each of [widths] lands on when they wrap like words. */
private fun wrap(widths: List<Int>, gap: Int, width: Int): List<Int> {
    var line = 0
    var x = 0
    return widths.mapIndexed { i, w ->
        if (i > 0 && x + gap + w > width) { line++; x = w } else x += (if (i > 0) gap else 0) + w
        line
    }
}

/**
 * Which folder chips to show on one line, from their widths in [names]. When not all fit, the first ones
 * stay, the chosen folder ([chosen], or -1) is among them, long names are cut, and there is room left for
 * [more] and [new] at the end. Only where a cut name would be shorter than [least] (very large text on a
 * small phone) the chips take a second line.
 */
internal fun foldersInSight(names: List<Int>, chosen: Int, all: Int, more: Int, new: Int, gap: Int, width: Int, least: Int): FolderRow {
    val room = width - all - more - new - 3 * gap
    val rows = if (room < least) 2 else 1
    fun fits(widths: List<Int>) = wrap(widths, gap, width).last() < rows
    if (fits(listOf(all) + names + new)) return FolderRow(names.indices.toList(), width)
    // on two lines the chosen folder still has to fit next to "Alle"
    val longest = if (rows == 1) room else width - all - gap
    val cut = names.map { it.coerceAtMost(longest) }
    if (fits(listOf(all) + cut + new)) return FolderRow(names.indices.toList(), longest)
    for (count in names.size - 1 downTo 0) {
        val shown = (0 until count).toList() + listOfNotNull(chosen.takeIf { it >= count })
        if (shown.size < names.size && fits(listOf(all) + shown.map { cut[it] } + more + new)) return FolderRow(shown, longest)
    }
    return FolderRow(listOfNotNull(chosen.takeIf { it >= 0 }), longest)
}

/** 36 dp to look at, 48 dp to touch. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun Chip(
    text: String,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
    chosen: Boolean? = null,
    end: ImageVector? = null,
    label: String? = null,
    onLongClick: (() -> Unit)? = null,
    longClickLabel: String? = null,
) {
    val paper = N88.paper
    val on = chosen == true
    val shape = MaterialTheme.shapes.small
    val touch = remember { MutableInteractionSource() }
    val tint = if (on) paper.onAction else MaterialTheme.colorScheme.onSurface
    Box(
        modifier.heightIn(min = 48.dp)
            .combinedClickable(
                interactionSource = touch, indication = null, role = if (chosen == null) Role.Button else Role.Tab,
                onLongClickLabel = longClickLabel, onLongClick = onLongClick, onClick = onClick,
            )
            .semantics { if (chosen != null) selected = chosen; if (label != null) contentDescription = label },
        contentAlignment = Alignment.Center,
    ) {
        Row(
            Modifier.padding(vertical = 2.dp).heightIn(min = 36.dp).clip(shape)
                .background(if (on) paper.action else Color.Transparent)
                .border(if (on) 1.5.dp else 1.dp, if (on) paper.actionEdge else MaterialTheme.colorScheme.onSurfaceVariant, shape)
                .indication(touch, ripple())
                .padding(horizontal = CHIP_PADDING, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(CHIP_ICON_GAP),
        ) {
            if (on) Icon(AppIcons.Check, contentDescription = null, tint = tint, modifier = Modifier.size(CHIP_ICON))
            if (text.isNotEmpty()) Text(
                text, style = if (on) MaterialTheme.typography.labelMedium else MaterialTheme.typography.labelSmall,
                color = tint, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false),
            )
            end?.let { Icon(it, contentDescription = null, tint = tint, modifier = Modifier.size(CHIP_ICON)) }
        }
    }
}
