package dev.n88badge.app.ui.welcome

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.platform.LocalWindowInfo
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

/**
 * First start: what the app does, and connecting the badge. Disappears once a badge is paired or skipped.
 * The picture reaches up behind the status bar, so this screen is placed without room for it.
 */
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
        top = { SeoulPanorama(Modifier.fillMaxWidth().height(panoramaHeight()), dark = N88.paper.dark) },
        bottom = {
            if (step != BadgeStep.Idle) BadgePanel(step, onCancel = { app.cancelBadgeAction() })
            else {
                PrimaryButton(stringResource(R.string.badge_pair), onClick = pair)
                QuietButton(stringResource(R.string.welcome_later), onClick = { app.scope.launch { app.settings.setWelcomeDone() } })
            }
        },
    ) {
        Text(
            stringResource(R.string.welcome_title), style = MaterialTheme.typography.displaySmall,
            modifier = Modifier.padding(top = 16.dp).semantics { heading() },
        )
        Hint(stringResource(R.string.welcome_body))
        Box(Modifier.padding(top = 8.dp)) { PairSteps() }
    }
}

/** As large as it looks good in, but with large text or on a short screen the words come first. */
@Composable
private fun panoramaHeight() = with(LocalDensity.current) {
    val window = LocalWindowInfo.current.containerSize
    val share = if (fontScale > 1.35f) 0.27f else 0.36f
    minOf(window.width * 0.8f, window.height * share).toDp() + WindowInsets.safeDrawing.getTop(this).toDp()
}
