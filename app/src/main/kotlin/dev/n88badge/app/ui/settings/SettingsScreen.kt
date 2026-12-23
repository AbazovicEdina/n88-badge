package dev.n88badge.app.ui.settings

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.n88badge.app.BuildConfig
import dev.n88badge.app.R
import dev.n88badge.app.container
import dev.n88badge.app.data.Accent
import dev.n88badge.app.data.Ink
import dev.n88badge.app.data.Tape
import dev.n88badge.app.data.TapeColor
import dev.n88badge.app.data.ThemeMode
import dev.n88badge.app.data.isOwnColor
import dev.n88badge.app.ui.AppIcons
import dev.n88badge.app.ui.BadgePicture
import dev.n88badge.app.ui.FitRow
import dev.n88badge.app.ui.Hint
import dev.n88badge.app.ui.ListRow
import dev.n88badge.app.ui.LocalNavigator
import dev.n88badge.app.ui.PaperCard
import dev.n88badge.app.ui.PaperScreen
import dev.n88badge.app.ui.Route
import dev.n88badge.app.ui.RowArrow
import dev.n88badge.app.ui.RowDivider
import dev.n88badge.app.ui.ScreenHeader
import dev.n88badge.app.ui.SectionTitle
import dev.n88badge.app.ui.Segmented
import dev.n88badge.app.ui.Swatches
import dev.n88badge.app.ui.WashiTape
import dev.n88badge.app.ui.tapeColor
import dev.n88badge.app.ui.theme.EDGE_CONTRAST
import dev.n88badge.app.ui.theme.N88
import dev.n88badge.app.ui.theme.Space
import dev.n88badge.app.ui.theme.accentColor
import dev.n88badge.app.ui.theme.contrast
import dev.n88badge.protocol.Control
import kotlinx.coroutines.launch

/**
 * Settings, most used first: how the app looks, the own app icon, and at the end the badge, which is
 * set up once and has its own page.
 */
@Composable
fun SettingsScreen() {
    val app = LocalContext.current.container
    val nav = LocalNavigator.current
    val theme by app.settings.theme.collectAsStateWithLifecycle(ThemeMode.SYSTEM)
    val accent by app.settings.accent.collectAsStateWithLifecycle(Accent.PINE.ordinal)
    val ink by app.settings.ink.collectAsStateWithLifecycle(Ink.AUTO)
    val tape by app.settings.tape.collectAsStateWithLifecycle(Tape.PLAIN)
    val tapeColor by app.settings.tapeColor.collectAsStateWithLifecycle(TapeColor.SAGE.ordinal)
    val name by app.settings.badgeName.collectAsStateWithLifecycle(null)
    val language by app.settings.badgeLanguage.collectAsStateWithLifecycle(Control.LANGUAGE_ENGLISH)
    val address by app.settings.badgeAddress.collectAsStateWithLifecycle(null)
    val playlists by app.playlists.playlists.collectAsStateWithLifecycle(emptyList())
    val iconPicker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) nav.go(Route.Icon(uri.toString()))
    }
    // null until read: the switch then appears in its place at once, instead of sliding over from "off"
    val giftsKnown by app.settings.giftsOn.collectAsStateWithLifecycle(null)
    val giftsOn = giftsKnown == true
    // for a gift file that was saved first, e.g. from a mail
    val giftPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            app.gifts.receive(uri)
            nav.go(Route.Gift)
        }
    }

    PaperScreen(top = { ScreenHeader(stringResource(R.string.settings), onBack = { nav.back() }) }) {
        SectionTitle(stringResource(R.string.look))
        Segmented(
            ThemeMode.entries.map { stringResource(themeLabel(it)) }, theme.ordinal,
            icons = ThemeMode.entries.map { themeIcon(it) },
        ) { i -> app.scope.launch { app.settings.setTheme(ThemeMode.entries[i]) } }
        PaperCard(Modifier.padding(top = 4.dp), padding = 0.dp) {
            Column {
                Box(Modifier.heightIn(min = 76.dp).padding(horizontal = Space.card, vertical = 8.dp), contentAlignment = Alignment.CenterStart) {
                    FitRow(
                        fill = false,
                        first = {
                            Row(Modifier.padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                Icon(AppIcons.Palette, contentDescription = null)
                                Text(stringResource(R.string.accent), style = MaterialTheme.typography.bodyLarge)
                            }
                        },
                        second = {
                            val names = listOf(R.string.fill_pine, R.string.fill_sage, R.string.fill_plum).map { stringResource(it) }
                            // as they look in this theme
                            val dark = N88.paper.dark
                            Swatches(names.mapIndexed { i, name -> accentColor(i, dark) to name }, accent) { c ->
                                app.scope.launch { app.settings.setAccent(c) }
                            }
                        },
                    )
                }
                Column(Modifier.padding(start = Space.card, end = Space.card, bottom = Space.card), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(stringResource(R.string.ink), style = MaterialTheme.typography.bodyMedium)
                    Segmented(Ink.entries.map { stringResource(inkLabel(it)) }, ink.ordinal) { i -> app.scope.launch { app.settings.setInk(Ink.entries[i]) } }
                    if (contrast(N88.paper.action, N88.paper.onAction) < EDGE_CONTRAST) Hint(stringResource(R.string.ink_hard))
                }
                RowDivider(Modifier.padding(horizontal = Space.card))
                SettingRow(
                    AppIcons.Tape, stringResource(R.string.tape), stringResource(patternLabel(tape)) + " · " + tapeColorName(tapeColor),
                    onClick = { nav.go(Route.TapeSettings) },
                    trailing = { WashiTape(tape, tapeColor(tapeColor), Modifier.rotate(-6f).size(width = 42.dp, height = 20.dp)) },
                )
            }
        }
        Hint(stringResource(R.string.font_size_hint))

        SectionTitle(stringResource(R.string.icon_title))
        PaperCard(padding = 0.dp) {
            SettingRow(
                AppIcons.Image, stringResource(R.string.icon_own), stringResource(R.string.icon_row),
                onClick = { iconPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
                trailing = {
                    Box(Modifier.size(44.dp).clip(RoundedCornerShape(14.dp)).background(N88.paper.action).border(1.5.dp, N88.paper.actionEdge, RoundedCornerShape(14.dp)), contentAlignment = Alignment.Center) {
                        Icon(AppIcons.Badge, contentDescription = null, tint = N88.paper.onAction)
                    }
                },
            )
        }

        SectionTitle(stringResource(R.string.badge_section))
        PaperCard(padding = 0.dp) {
            SettingRow(
                AppIcons.Badge, name ?: stringResource(R.string.badge_default_name),
                if (address == null) stringResource(R.string.line_not_paired) else stringResource(R.string.badge_menus, stringResource(languageLabel(language))),
                onClick = { nav.go(Route.BadgeSettings) },
                trailing = { BadgePicture(playlists.firstOrNull { it.entity.badgeFileName != null }, 44.dp) },
            )
        }
        Hint(stringResource(R.string.badge_settings_hint))

        SectionTitle(stringResource(R.string.gifts_section))
        PaperCard(padding = 0.dp) {
            Column {
                SettingRow(AppIcons.Open, stringResource(R.string.gift_open), stringResource(R.string.gift_open_row), onClick = { giftPicker.launch(arrayOf("*/*")) })
                RowDivider(Modifier.padding(horizontal = Space.card))
                ListRow(
                    stringResource(R.string.gifts_send), stringResource(R.string.gifts_send_row),
                    Modifier.toggleable(giftsOn, enabled = giftsKnown != null, role = Role.Switch) { on -> app.scope.launch { app.settings.setGiftsOn(on) } }
                        .padding(horizontal = Space.card),
                    leading = { Icon(AppIcons.Share, contentDescription = null) },
                    trailing = { if (giftsKnown != null) Switch(giftsOn, onCheckedChange = null) else Box(Modifier.size(52.dp, 32.dp)) },
                )
                // the way in for sending; each playlist's menu has it too
                if (giftsOn) {
                    RowDivider(Modifier.padding(horizontal = Space.card))
                    SettingRow(AppIcons.Gift, stringResource(R.string.gift_pack_title), stringResource(R.string.gift_pack_row), onClick = { nav.go(Route.GiftPack()) })
                }
            }
        }

        SectionTitle(stringResource(R.string.about_app))
        PaperCard(padding = 0.dp) {
            // rows of one card sit right on the line between them, without the card's own gaps
            Column {
                SettingRow(AppIcons.Info, stringResource(R.string.intro_row), stringResource(R.string.intro_row_hint), onClick = { nav.go(Route.Intro) })
                RowDivider(Modifier.padding(horizontal = Space.card))
                SettingRow(AppIcons.Lock, stringResource(R.string.privacy), stringResource(R.string.privacy_row), onClick = { nav.go(Route.Privacy) })
            }
        }

        Column(Modifier.fillMaxWidth().padding(top = 24.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Hint(stringResource(R.string.version, BuildConfig.VERSION_NAME), textAlign = TextAlign.Center)
            Hint(stringResource(R.string.credits), textAlign = TextAlign.Center)
        }
    }
}

/** One line of a settings card: an icon, a title with its current value below, and an arrow to go on. */
@Composable
internal fun SettingRow(icon: ImageVector, title: String, value: String, onClick: () -> Unit, trailing: (@Composable () -> Unit)? = null) {
    ListRow(
        title, value, Modifier.clickable(role = Role.Button, onClick = onClick).padding(horizontal = Space.card),
        leading = { Icon(icon, contentDescription = null) },
        trailing = {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                trailing?.invoke()
                RowArrow()
            }
        },
    )
}

internal fun themeLabel(mode: ThemeMode) = when (mode) {
    ThemeMode.SYSTEM -> R.string.theme_system
    ThemeMode.LIGHT -> R.string.theme_light
    ThemeMode.DARK -> R.string.theme_dark
}

private fun themeIcon(mode: ThemeMode) = when (mode) {
    ThemeMode.SYSTEM -> AppIcons.Phone
    ThemeMode.LIGHT -> AppIcons.Sun
    ThemeMode.DARK -> AppIcons.Moon
}

private fun inkLabel(ink: Ink) = when (ink) {
    Ink.AUTO -> R.string.ink_auto
    Ink.WHITE -> R.string.ink_white
    Ink.BLACK -> R.string.ink_black
}

internal fun patternLabel(tape: Tape) = when (tape) {
    Tape.PLAIN -> R.string.tape_plain
    Tape.STRIPES -> R.string.tape_stripes
    Tape.DOTS -> R.string.tape_dots
}

internal fun tapeColorLabel(color: TapeColor) = when (color) {
    TapeColor.SAGE -> R.string.tape_sage
    TapeColor.SAND -> R.string.tape_sand
    TapeColor.ROSE -> R.string.tape_rose
    TapeColor.PLUM -> R.string.tape_plum
    TapeColor.SKY -> R.string.tape_sky
    TapeColor.BUTTER -> R.string.tape_butter
}

/** The name of a tape colour from the settings, also of a mixed one. */
@Composable
private fun tapeColorName(choice: Int) =
    stringResource(if (isOwnColor(choice)) R.string.color_own else tapeColorLabel(TapeColor.entries[choice]))

internal fun languageLabel(code: Int) = if (code == Control.LANGUAGE_GERMAN) R.string.language_german else R.string.language_english
