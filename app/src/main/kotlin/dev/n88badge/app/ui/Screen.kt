package dev.n88badge.app.ui

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.n88badge.app.R
import dev.n88badge.app.ui.theme.N88
import dev.n88badge.app.ui.theme.Space

/** Height of the buttons at the bottom of the current screen, so messages and the end of a list stay above them. */
class BottomArea {
    var heightPx by mutableIntStateOf(0)
}

val LocalBottomArea = staticCompositionLocalOf { BottomArea() }

/**
 * The frame of every screen: a header, content that scrolls, and a fixed area at the bottom for the main
 * buttons. [dimmed] darkens everything below the header while a menu is open. [centered]: short content
 * sits in the middle of the free space (and still scrolls when it does not fit).
 */
@Composable
fun PaperScreen(
    modifier: Modifier = Modifier,
    top: (@Composable () -> Unit)? = null,
    bottom: (@Composable ColumnScope.() -> Unit)? = null,
    scroll: ScrollState = rememberScrollState(),
    onViewport: ((Rect) -> Unit)? = null,
    dimmed: Boolean = false,
    centered: Boolean = false,
    content: @Composable ColumnScope.() -> Unit,
) = ScreenFrame(modifier, top, bottom, dimmed) {
    BoxWithConstraints(Modifier.fillMaxSize().scrollThumb { scroll.progress() }) {
        Column(
            Modifier.fillMaxSize()
                .then(if (onViewport != null) Modifier.onGloballyPositioned { onViewport(it.boundsInRoot()) } else Modifier)
                .verticalScroll(scroll)
                .then(if (centered) Modifier.heightIn(min = maxHeight) else Modifier)
                .padding(horizontal = Space.edge).padding(top = if (top == null) Space.top else 4.dp, bottom = 16.dp),
            verticalArrangement = if (centered) Arrangement.spacedBy(Space.item, Alignment.CenterVertically) else Arrangement.spacedBy(Space.item),
            content = content,
        )
    }
}

/**
 * The same frame for long lists: only the rows in sight exist. [floating] is a button that hovers over
 * the list at the bottom right; the list ends above it.
 */
@Composable
fun PaperListScreen(
    modifier: Modifier = Modifier,
    top: (@Composable () -> Unit)? = null,
    bottom: (@Composable ColumnScope.() -> Unit)? = null,
    floating: (@Composable () -> Unit)? = null,
    state: LazyListState = rememberLazyListState(),
    spacing: Arrangement.Vertical = Arrangement.spacedBy(Space.item),
    content: LazyListScope.() -> Unit,
) = ScreenFrame(modifier, top, bottom, dimmed = false, floating) {
    val covered = if (floating == null) 0.dp else with(LocalDensity.current) { LocalBottomArea.current.heightPx.toDp() }
    LazyColumn(
        Modifier.fillMaxSize().scrollThumb { state.progress() },
        state = state,
        contentPadding = PaddingValues(start = Space.edge, end = Space.edge, top = 4.dp, bottom = 16.dp + covered),
        verticalArrangement = spacing,
        content = content,
    )
}

@Composable
private fun ScreenFrame(
    modifier: Modifier,
    top: (@Composable () -> Unit)?,
    bottom: (@Composable ColumnScope.() -> Unit)?,
    dimmed: Boolean,
    floating: (@Composable () -> Unit)? = null,
    body: @Composable () -> Unit,
) {
    val area = LocalBottomArea.current
    val veil = N88.paper.veil
    if (bottom == null && floating == null) SideEffect { area.heightPx = 0 }
    Column(modifier.fillMaxSize()) {
        top?.invoke()
        Column(Modifier.weight(1f).drawWithContent { drawContent(); if (dimmed) drawRect(veil) }) {
            Box(Modifier.weight(1f).fillMaxWidth()) {
                body()
                if (floating != null) {
                    Box(Modifier.align(Alignment.BottomEnd).onSizeChanged { area.heightPx = it.height }.padding(Space.edge)) { floating() }
                }
            }
            if (bottom != null) {
                Column(
                    Modifier.fillMaxWidth().onSizeChanged { area.heightPx = it.height }
                        .padding(horizontal = Space.edge).padding(top = 12.dp, bottom = 4.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    content = bottom,
                )
            }
        }
    }
}

/**
 * Top of a screen: the back arrow ([onBack]; the start screen has none and a larger title), the title,
 * and up to two actions on the right. Tapping the title does [onTitleClick], if there is one.
 */
@Composable
fun ScreenHeader(
    title: String,
    onBack: (() -> Unit)? = null,
    backIcon: ImageVector = AppIcons.Back,
    backLabel: String = stringResource(R.string.back),
    onTitleClick: (() -> Unit)? = null,
    titleClickLabel: String? = null,
    actions: @Composable RowScope.() -> Unit = {},
) {
    Row(
        Modifier.fillMaxWidth().heightIn(min = 68.dp).padding(horizontal = 8.dp, vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (onBack != null) HeaderIcon(backIcon, backLabel, onClick = onBack)
        Text(
            title,
            style = if (onBack == null) MaterialTheme.typography.headlineLarge else MaterialTheme.typography.headlineMedium,
            maxLines = 2, overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f)
                .then(if (onTitleClick != null) Modifier.clickable(role = Role.Button, onClickLabel = titleClickLabel, onClick = onTitleClick) else Modifier)
                .padding(start = if (onBack == null) 12.dp else 0.dp, end = 4.dp)
                .semantics { heading() },
        )
        actions()
    }
}

/** An icon in the header, with a touch area of 48 dp. */
@Composable
fun HeaderIcon(icon: ImageVector, label: String, modifier: Modifier = Modifier, enabled: Boolean = true, onClick: () -> Unit) {
    IconButton(onClick = onClick, enabled = enabled, modifier = modifier) {
        Icon(icon, contentDescription = label, tint = MaterialTheme.colorScheme.onSurface)
    }
}

// ---------------------------------------------------------------- scroll thumb

/**
 * A short bar at the right edge that shows there is more to see, and where in the content the screen
 * is. Always visible while the content is longer than the screen, never otherwise. [progress] is 0 at
 * the top, 1 at the end, or null when everything fits.
 */
@Composable
internal fun Modifier.scrollThumb(progress: () -> Float?): Modifier {
    val color = MaterialTheme.colorScheme.onSurfaceVariant
    return drawWithContent {
        drawContent()
        progress()?.let { drawThumb(color, it) }
    }
}

private fun androidx.compose.ui.graphics.drawscope.DrawScope.drawThumb(color: Color, progress: Float) {
    val width = 3.dp.toPx()
    val margin = 3.dp.toPx()
    val height = minOf(84.dp.toPx(), size.height / 2)
    drawRoundRect(
        color, topLeft = Offset(size.width - width - margin, margin + (size.height - height - 2 * margin) * progress.coerceIn(0f, 1f)),
        size = Size(width, height), cornerRadius = CornerRadius(width / 2),
    )
}

internal fun ScrollState.progress(): Float? =
    if (maxValue <= 0 || maxValue == Int.MAX_VALUE) null else value.toFloat() / maxValue

/** In a lazy list the rows out of sight have no known height, so this counts rows instead of pixels. */
internal fun LazyListState.progress(): Float? {
    if (!canScrollForward && !canScrollBackward) return null
    val info = layoutInfo
    val first = info.visibleItemsInfo.firstOrNull() ?: return null
    val last = info.visibleItemsInfo.last()
    val end = info.viewportEndOffset - info.afterContentPadding
    val above = first.index + (-first.offset).coerceAtLeast(0).toFloat() / first.size.coerceAtLeast(1)
    val below = info.totalItemsCount - 1 - last.index + (last.offset + last.size - end).coerceAtLeast(0).toFloat() / last.size.coerceAtLeast(1)
    return if (above + below <= 0f) null else above / (above + below)
}
