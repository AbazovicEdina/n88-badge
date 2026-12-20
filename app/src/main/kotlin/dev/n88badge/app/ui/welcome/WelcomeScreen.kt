package dev.n88badge.app.ui.welcome

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.n88badge.app.R
import dev.n88badge.app.badge.BadgeStep
import dev.n88badge.app.container
import dev.n88badge.app.ui.Hint
import dev.n88badge.app.ui.LocalSnackbar
import dev.n88badge.app.ui.PaperScreen
import dev.n88badge.app.ui.PrimaryButton
import dev.n88badge.app.ui.QuietButton
import dev.n88badge.app.ui.badge.BadgePanel
import dev.n88badge.app.ui.badge.PairSteps
import dev.n88badge.app.ui.badge.problemRes
import dev.n88badge.app.ui.badge.rememberBadgeAccess
import dev.n88badge.app.ui.theme.N88
import kotlinx.coroutines.launch

/** First start: what the app does, and connecting the badge. Disappears once a badge is paired or skipped. */
@Composable
fun WelcomeScreen() {
    val app = LocalContext.current.container
    val resources = LocalResources.current
    val snackbar = LocalSnackbar.current
    val step by app.badge.step.collectAsStateWithLifecycle()
    LaunchedEffect(Unit) { app.problems.collect { snackbar.showSnackbar(resources.getString(problemRes(it))) } }
    val pair = rememberBadgeAccess(
        onDenied = { app.scope.launch { snackbar.showSnackbar(resources.getString(R.string.permission_needed)) } },
    ) { app.badgeAction { app.badge.pair() } }

    PaperScreen(
        bottom = {
            if (step != BadgeStep.Idle) BadgePanel(step, onCancel = { app.cancelBadgeAction() })
            else {
                PrimaryButton(stringResource(R.string.badge_pair), onClick = pair)
                QuietButton(stringResource(R.string.welcome_later), onClick = { app.scope.launch { app.settings.setWelcomeDone() } })
            }
        },
    ) {
        Box(Modifier.fillMaxWidth().padding(top = 28.dp, bottom = 12.dp), contentAlignment = Alignment.Center) { BadgeDrawing() }
        Text(stringResource(R.string.welcome_title), style = MaterialTheme.typography.displaySmall, modifier = Modifier.semantics { heading() })
        Hint(stringResource(R.string.welcome_body))
        Box(Modifier.padding(top = 12.dp)) { PairSteps() }
    }
}

/** The badge as a simple drawing: white screen with the paper heart, a ring, the Bluetooth button and a dashed loop. */
@Composable
private fun BadgeDrawing() {
    val casing = MaterialTheme.colorScheme.onSurfaceVariant
    val accent = MaterialTheme.colorScheme.primary
    val kraft = N88.paper.kraft
    Canvas(Modifier.size(168.dp)) {
        val c = Offset(size.width / 2, size.height / 2)
        val r = size.minDimension * 0.34f
        // the endless loop around it
        drawCircle(kraft, radius = r + 22.dp.toPx(), center = c, style = Stroke(1.5.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 10f))))
        drawCircle(casing, radius = r + 6.dp.toPx(), center = c, style = Stroke(2.dp.toPx()))
        drawCircle(Color.White, radius = r + 5.dp.toPx(), center = c)
        // the paper heart of the app icon on its screen (icon units: screen radius 22.5)
        val k = r / 22.5f * 1.2f
        fun p(x: Float, y: Float) = Offset(c.x + x * k, c.y + (y - 0.8f) * k)
        val heart = Path().apply {
            p(0f, 10.5f).let { moveTo(it.x, it.y) }
            p(-8.7f, 2f).let { lineTo(it.x, it.y) }
            val a = p(-11.1f, -0.4f); val b = p(-11.1f, -4.2f); val e = p(-8.7f, -6.6f)
            cubicTo(a.x, a.y, b.x, b.y, e.x, e.y)
            val a2 = p(-6.4f, -8.9f); val b2 = p(-2.7f, -8.8f); val e2 = p(-0.5f, -6.5f)
            cubicTo(a2.x, a2.y, b2.x, b2.y, e2.x, e2.y)
            p(0f, -6f).let { lineTo(it.x, it.y) }
            p(0.5f, -6.5f).let { lineTo(it.x, it.y) }
            val a3 = p(2.7f, -8.8f); val b3 = p(6.4f, -8.9f); val e3 = p(8.7f, -6.6f)
            cubicTo(a3.x, a3.y, b3.x, b3.y, e3.x, e3.y)
            val a4 = p(11.1f, -4.2f); val b4 = p(11.1f, -0.4f); val e4 = p(8.7f, 2f)
            cubicTo(a4.x, a4.y, b4.x, b4.y, e4.x, e4.y)
            close()
        }
        drawPath(heart, accent)
        // the Bluetooth button, at about four o'clock on the rim
        val rim = r + 6.dp.toPx()
        drawArc(
            accent, startAngle = 22f, sweepAngle = 16f, useCenter = false,
            topLeft = Offset(c.x - rim, c.y - rim), size = Size(rim * 2, rim * 2), style = Stroke(4.dp.toPx(), cap = StrokeCap.Round),
        )
    }
}
