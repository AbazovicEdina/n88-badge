package dev.n88badge.app.ui.welcome

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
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
import dev.n88badge.app.ui.AppIcons
import dev.n88badge.app.ui.Hint
import dev.n88badge.app.ui.LocalSnackbar
import dev.n88badge.app.ui.PaperScreen
import dev.n88badge.app.ui.PrimaryButton
import dev.n88badge.app.ui.QuietButton
import dev.n88badge.app.ui.badge.BadgePanel
import dev.n88badge.app.ui.badge.problemRes
import dev.n88badge.app.ui.badge.rememberBadgeAccess
import dev.n88badge.app.ui.theme.N88
import kotlinx.coroutines.launch

/**
 * First start: what the app does, three cards on how the badge works, then connecting the badge and
 * its result. Disappears once that result is seen or the user skips it. The picture of the first page
 * reaches up behind the status bar, so this screen is placed without room for it.
 */
@Composable
fun WelcomeScreen() {
    val app = LocalContext.current.container
    val resources = LocalResources.current
    val snackbar = LocalSnackbar.current
    val step by app.badge.step.collectAsStateWithLifecycle()
    val paired by app.paired.collectAsStateWithLifecycle()
    val badgeName by app.settings.badgeName.collectAsStateWithLifecycle(null)
    // 0: hello, then the cards
    var page by rememberSaveable { mutableIntStateOf(0) }
    LaunchedEffect(Unit) { app.problems.collect { snackbar.showSnackbar(resources.getString(problemRes(it))) } }
    val pair = rememberBadgeAccess(
        onDenied = { app.scope.launch { snackbar.showSnackbar(resources.getString(R.string.permission_needed)) } },
    ) { app.pairBadge(welcome = true) }
    val done = {
        app.scope.launch { app.settings.setWelcomeDone() }
        app.clearPaired()
    }
    val outcome = paired?.takeIf { it.welcome }
    val idle = step == BadgeStep.Idle
    BackHandler(page > 0 && idle) { if (outcome != null) app.clearPaired() else page-- }

    if (page == 0) {
        PaperScreen(
            top = { SeoulPanorama(Modifier.fillMaxWidth().height(panoramaHeight()), dark = N88.paper.dark) },
            bottom = {
                PrimaryButton(stringResource(R.string.welcome_next), onClick = { page = 1 })
                QuietButton(stringResource(R.string.welcome_later), onClick = done)
            },
        ) {
            Text(
                stringResource(R.string.welcome_title), style = MaterialTheme.typography.displaySmall,
                modifier = Modifier.padding(top = 16.dp).semantics { heading() },
            )
            Hint(stringResource(R.string.welcome_body))
        }
        return
    }
    PaperScreen(
        // only the first page has a picture behind the status bar
        modifier = Modifier.windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Top)),
        centered = true,
        bottom = {
            when {
                !idle -> BadgePanel(step, onCancel = { app.cancelBadgeAction() })
                outcome?.found == true -> PrimaryButton(stringResource(R.string.pair_done_go), onClick = done)
                outcome != null -> {
                    PrimaryButton(stringResource(R.string.try_again), icon = AppIcons.Refresh, onClick = pair)
                    QuietButton(stringResource(R.string.welcome_later), onClick = done)
                }
                page < INTRO_PAGES -> PrimaryButton(stringResource(R.string.welcome_next), onClick = { page++ })
                else -> {
                    PrimaryButton(stringResource(R.string.badge_pair), onClick = pair)
                    QuietButton(stringResource(R.string.welcome_later), onClick = done)
                }
            }
        },
    ) {
        if (outcome != null && idle) PairOutcome(outcome.found, badgeName ?: stringResource(R.string.badge_default_name))
        else IntroCard(page - 1)
    }
}

/** As large as it looks good in, but with large text or on a short screen the words come first. */
@Composable
private fun panoramaHeight() = with(LocalDensity.current) {
    val window = LocalWindowInfo.current.containerSize
    val share = if (fontScale > 1.35f) 0.27f else 0.36f
    minOf(window.width * 0.8f, window.height * share).toDp() + WindowInsets.safeDrawing.getTop(this).toDp()
}
