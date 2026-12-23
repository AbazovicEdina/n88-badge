package dev.n88badge.app

import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Shader
import android.net.Uri
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Surface
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipe
import androidx.compose.ui.test.swipeUp
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import androidx.test.espresso.IdlingPolicies
import com.github.takahirom.roborazzi.ExperimentalRoborazziApi
import com.github.takahirom.roborazzi.captureScreenRoboImage
import dev.n88badge.app.badge.BadgeSnapshot
import dev.n88badge.app.badge.BadgeStep
import dev.n88badge.app.badge.Problem
import dev.n88badge.app.badge.UploadState
import dev.n88badge.app.badge.Work
import dev.n88badge.app.data.Accent
import dev.n88badge.app.data.BadgeImage
import dev.n88badge.app.data.BadgeLook
import dev.n88badge.app.data.BadgeState
import dev.n88badge.app.data.Covers
import dev.n88badge.app.data.Ink
import dev.n88badge.app.data.ItemEntity
import dev.n88badge.app.data.MediaKind
import dev.n88badge.app.data.Tape
import dev.n88badge.app.data.TapeColor
import dev.n88badge.app.data.ThemeMode
import dev.n88badge.app.gift.GiftFile
import dev.n88badge.app.gift.GiftPart
import dev.n88badge.app.ui.AppIcons
import dev.n88badge.app.ui.NotePanel
import dev.n88badge.app.ui.PaperCard
import dev.n88badge.app.ui.PaperScreen
import dev.n88badge.app.ui.PrimaryButton
import dev.n88badge.app.ui.Segmented
import dev.n88badge.app.ui.SpaceBar
import dev.n88badge.app.ui.badge.BadgePanel
import dev.n88badge.app.ui.editor.FillRow
import dev.n88badge.app.ui.playlists.PlaylistTicket
import dev.n88badge.app.ui.theme.N88Theme
import dev.n88badge.app.ui.upload.UploadContent
import dev.n88badge.app.ui.welcome.PairOutcome
import dev.n88badge.app.ui.welcome.PairOutcomeDialog
import dev.n88badge.media.Crop
import dev.n88badge.protocol.BrowseEntry
import java.io.File
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

class LightScreensTest : ScreenPictures() {
    @Test
    fun screens() {
        // before anything is set up, the app greets
        settle { compose.onAllNodes(hasScrollAction()).fetchSemanticsNodes().isNotEmpty() }
        capture("light-welcome")
        tour(dark = false)
    }
}

class DarkScreensTest : ScreenPictures(firstNumber = 30) {
    @Test
    fun screens() = tour(dark = true)
}

/** The same screens on narrow and wide phones, with large text, long names and more folders than fit. */
class UsualSizeScreensTest : SizePictures(60, width = 384, fontScale = 1f)
class NarrowSizeScreensTest : SizePictures(70, width = 320, fontScale = 1f)
class NarrowLargeTextScreensTest : SizePictures(80, width = 320, fontScale = 1.3f)
class LargestTextScreensTest : SizePictures(90, width = 412, fontScale = 2f)

abstract class SizePictures(firstNumber: Int, private val width: Int, private val fontScale: Float) : ScreenPictures(firstNumber) {
    @Test
    fun screens() {
        seed()
        runBlocking {
            val repo = app.playlists
            listOf("Alltag", "Freunde", "Katzen", "Konzerte", "Uni", "Seoul 2026", "Weihnachten und Silvester", "Essen", "Blumen").forEach { repo.createFolder(it) }
            val pics = (0 until 6).map { picture(it) }
            listOf("Ein ziemlich langer Name für eine Playlist mit vielen Bildern", "Konzertabend", "Katzenbilder", "Frühling").forEachIndexed { i, n ->
                repo.addMedia(repo.create(n), pics.subList(i, i + 2))
            }
            app.settings.setBadgeState(BadgeState(freeKib = 2_870, files = listOf("v_100.avi", "v_200.avi"), at = System.currentTimeMillis(), battery = 12))
        }
        val m = "w$width-x$fontScale"
        RuntimeEnvironment.setQualifiers("w${width}dp-h832dp-xhdpi")
        RuntimeEnvironment.setFontScale(fontScale)
        compose.activityRule.scenario.recreate()

        settle { compose.onAllNodesWithText("Alle").fetchSemanticsNodes().isNotEmpty() }
        capture("$m-start")
        compose.onNode(hasContentDescription("Neuer Ordner")).assertIsDisplayed()
        compose.onNode(hasContentDescription("Alle Ordner zeigen")).performClick(); settle()
        capture("$m-folders")
        compose.onAllNodes(hasScrollAction() and hasAnyAncestor(isDialog()))[0].performScrollToNode(hasText("Seoul 2026")); settle()
        compose.onNodeWithText("Seoul 2026").performClick(); settle()
        capture("$m-folder-chosen")
        compose.onNode(hasContentDescription("Neuer Ordner")).assertIsDisplayed()
        compose.onNodeWithText("Seoul 2026").assertIsDisplayed()
        open("Alle")

        bringIntoView("Sommer am See")
        open("Sommer am See"); capture("$m-playlist")
        compose.onNode(hasContentDescription("Mehr")).performClick(); settle(); capture("$m-menu")
        compose.onNodeWithText("In Ordner").performClick(); settle(); capture("$m-move")
        compose.onNodeWithText("Fertig").performClick(); settle()
        compose.onNodeWithText("Platz").performScrollTo(); settle(); capture("$m-playlist-down")
        open("Foto"); capture("$m-photo"); moveAndCenter("$m-photo-moved"); back()
        open("Video"); capture("$m-video"); back()
        compose.onNode(hasContentDescription("Vorschau abspielen")).performScrollTo().performClick()
        settle { compose.onAllNodesWithText("Das hat nicht geklappt", substring = true).fetchSemanticsNodes().isNotEmpty() }
        capture("$m-preview"); back()
        back()

        tap("Aufs Badge"); capture("$m-sync")
        bringIntoView("Alte behalten"); compose.onNodeWithText("Alte behalten").performClick(); settle(); capture("$m-sync-old")
        bringIntoView("Herbst im Park"); open("Herbst im Park"); capture("$m-sync-changes"); back()

        tap("Einstellungen"); capture("$m-settings")
        tap("Eigene Farbe"); capture("$m-mix"); compose.onNodeWithText("Abbrechen").performClick(); settle()
        open("N88"); capture("$m-badge-settings"); back()
        open("Datenschutz"); capture("$m-privacy")
    }
}

/** The first screen on different phones and text sizes, then the same steps on the badge's page. */
class WelcomeScreensTest : ScreenPictures(firstNumber = 160) {
    @Test
    fun screens() {
        for ((size, fontScale, theme) in listOf(
            Triple("w384dp-h832dp", 1f, ThemeMode.LIGHT), Triple("w384dp-h832dp", 1f, ThemeMode.DARK),
            Triple("w384dp-h832dp", 1.3f, ThemeMode.LIGHT), Triple("w412dp-h892dp", 2f, ThemeMode.LIGHT),
            Triple("w320dp-h640dp", 1f, ThemeMode.LIGHT),
        )) {
            runBlocking { app.settings.setTheme(theme) }
            RuntimeEnvironment.setQualifiers("$size-xhdpi")
            RuntimeEnvironment.setFontScale(fontScale)
            compose.activityRule.scenario.recreate()
            settle { compose.onAllNodesWithText("Hallo!").fetchSemanticsNodes().isNotEmpty() }
            compose.onNodeWithText("Weiter").assertIsDisplayed()
            capture("welcome-$size-x$fontScale-${theme.name.lowercase()}")
        }
        // the three cards on how the badge works, the last one also narrow with large text
        runBlocking { app.settings.setTheme(ThemeMode.LIGHT) }
        RuntimeEnvironment.setQualifiers("w360dp-h780dp-xhdpi")
        RuntimeEnvironment.setFontScale(1f)
        compose.activityRule.scenario.recreate()
        settle { compose.onAllNodesWithText("Hallo!").fetchSemanticsNodes().isNotEmpty() }
        for (card in 1..3) {
            compose.onNodeWithText("Weiter").performClick(); settle()
            capture("welcome-card-$card")
        }
        compose.onNodeWithText("Badge verbinden").assertIsDisplayed()
        RuntimeEnvironment.setQualifiers("w320dp-h640dp-xhdpi")
        RuntimeEnvironment.setFontScale(1.3f)
        compose.activityRule.scenario.recreate()
        settle { compose.onAllNodesWithText("Dann warten").fetchSemanticsNodes().isNotEmpty() }
        capture("welcome-card-3-narrow")
        RuntimeEnvironment.setQualifiers("w360dp-h780dp-xhdpi")
        RuntimeEnvironment.setFontScale(1f)
        compose.activityRule.scenario.recreate()
        settle { compose.onAllNodesWithText("Dann warten").fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithText("Später").performClick(); settle()
        open("N88"); capture("welcome-badge-page")
    }
}

/** The end of a pairing, on the first start and as the dialog of the badge pages. */
class PairScreensTest : ScreenPictures(firstNumber = 190) {
    @Test
    fun screens() {
        settle { compose.onAllNodesWithText("Hallo!").fetchSemanticsNodes().isNotEmpty() }
        for (found in listOf(true, false)) {
            compose.runOnUiThread {
                compose.activity.setContent {
                    N88Theme(false) {
                        Surface(Modifier.fillMaxSize()) {
                            PaperScreen(bottom = { PrimaryButton(if (found) "Los geht’s" else "Nochmal", onClick = {}) }, centered = true) { PairOutcome(found, "N88") }
                        }
                    }
                }
            }
            settle()
            capture("pair-${if (found) "done" else "missing"}")
            compose.runOnUiThread {
                compose.activity.setContent {
                    N88Theme(false) { Surface(Modifier.fillMaxSize()) { PairOutcomeDialog(found, "N88", {}, {}) } }
                }
            }
            settle()
            capture("pair-${if (found) "done" else "missing"}-dialog")
        }
    }
}

/** A gift as it comes from another app: opened, on the list while wrapped, unwrapped; and packing one. */
class GiftScreensTest : ScreenPictures(firstNumber = 200) {
    private val context get() = ApplicationProvider.getApplicationContext<N88App>()

    /** Hands [file] to the app as a messenger does when it is tapped. */
    private fun arrive(file: File) {
        compose.runOnUiThread { compose.activity.onNewIntent(Intent(Intent.ACTION_VIEW, Uri.fromFile(file))) }
    }

    private fun giftFile(): File {
        val clips = listOf("ref_1per5s.avi", "ref_24fps.avi").map { File("../core/media/src/test/resources/$it") }
        val parts = listOf(GiftPart("Winterlichter", clips[0], 15_000), GiftPart("Schneeflocken", clips[1], 2_000), GiftPart("Neujahr", clips[0], 15_000))
        return File(context.cacheDir, "Geschenk von Mina.n88").also { f ->
            f.outputStream().use { GiftFile.write(it, "6d1c8a52-3e7b-4f0a-9b2d-1c4e5f6a7b8c", "Mina", "Frohe Weihnachten! ♡", parts) }
        }
    }

    @Test
    fun screens() {
        seed()
        settle { compose.onAllNodesWithText("Sommer am See").fetchSemanticsNodes().isNotEmpty() }
        val gift = giftFile()
        arrive(gift)
        settle { compose.onAllNodesWithText("Ein Geschenk für dich").fetchSemanticsNodes().isNotEmpty() }
        capture("gift-open")
        compose.onNodeWithText("Aufs Badge laden").performClick(); settle()
        capture("gift-sync")
        compose.onAllNodesWithText("Überraschung 1").fetchSemanticsNodes().single()
        back()

        // gifts are the newest playlists, so they are on top; their folder may sit behind "Mehr" on a narrow phone
        settle { compose.onAllNodesWithText("Überraschung 1").fetchSemanticsNodes().isNotEmpty() }
        capture("gift-list")
        open("Überraschung 2"); capture("gift-wrapped")
        compose.onNodeWithText("Auspacken").performClick(); settle()
        settle { compose.onAllNodesWithText("Schneeflocken").fetchSemanticsNodes().isNotEmpty() }
        capture("gift-unwrapped")
        back()
        capture("gift-list-unwrapped")

        // the same file once more adds nothing
        arrive(gift)
        settle { compose.onAllNodesWithText("Dieses Geschenk ist schon in der App.").fetchSemanticsNodes().isNotEmpty() }
        capture("gift-again")
        compose.onNodeWithText("Erst mal in die App").performClick(); settle()
        assertEquals(3, runBlocking { app.playlists.playlists.first().count { it.isGift } })

        // something that is not a gift
        arrive(File(context.cacheDir, "Foto.n88").apply { writeBytes(ByteArray(2_000) { it.toByte() }) })
        settle { compose.onAllNodesWithText("Das ist kein N88-Geschenk.").fetchSemanticsNodes().isNotEmpty() }
        capture("gift-failed")
        compose.onNodeWithText("Zurück").performClick(); settle()

        // sending is off until it is turned on in the settings
        tap("Einstellungen")
        compose.onNodeWithText("Geschenk packen").assertDoesNotExist()
        compose.onNodeWithText("Geschenke verschicken").performScrollTo().performClick(); settle()
        scrollDown(); capture("gift-settings")
        open("Geschenk packen"); capture("gift-pack")
        scrollDown(); capture("gift-pack-down")
        back(); back()

        // and from one playlist's menu, with only that one checked
        bringIntoView("Geburtstag"); open("Geburtstag")
        compose.onNode(hasContentDescription("Mehr")).performClick(); settle()
        capture("gift-menu")
        compose.onNodeWithText("Als Geschenk verschicken").performClick(); settle()
        capture("gift-pack-one")
        compose.onNodeWithText("1 Playlist verschicken").assertExists()
    }
}

/** Nothing on the badge yet, and an own accent colour. */
class EmptyBadgeScreensTest : ScreenPictures(firstNumber = 130) {
    @Test
    fun screens() {
        runBlocking {
            val s = app.settings
            s.setWelcomeDone()
            s.setBadgeAddress("test-badge")
            s.setBadgeState(BadgeState(freeKib = 66_000, files = emptyList(), at = System.currentTimeMillis(), battery = 64))
            val repo = app.playlists
            listOf("Katzen", "Konzert").forEachIndexed { i, n -> repo.addMedia(repo.create(n), (0..i + 1).map { picture(it) }) }
            repo.setColor(repo.playlists.first().first().entity, 0xFFE8A87C.toInt())
        }
        for (dark in listOf(false, true)) {
            val m = "empty-${if (dark) "dark" else "light"}"
            runBlocking {
                app.settings.setTheme(if (dark) ThemeMode.DARK else ThemeMode.LIGHT)
                app.settings.setAccent(if (dark) 0xFF2A4B8D.toInt() else 0xFFF2C14E.toInt())
            }
            settle { compose.onAllNodesWithText("Katzen").fetchSemanticsNodes().isNotEmpty() }
            capture("$m-start")
            tap("Neuer Ordner"); capture("$m-new-folder"); compose.onNodeWithText("Abbrechen").performClick(); settle()
            tap("Aufs Badge"); capture("$m-sync"); open("Katzen"); capture("$m-sync-one"); back()
            open("N88"); capture("$m-badge"); back()
            tap("Einstellungen"); capture("$m-settings")
            back()
        }
    }
}

/** Parts that need a badge to show up, and the other two accent colours. */
class PartsScreensTest : ScreenPictures(firstNumber = 100) {
    @Test
    fun parts() {
        seed()
        val list = runBlocking { app.playlists.playlists.first() }
        for (accent in Accent.entries) for (dark in listOf(false, true)) {
            compose.runOnUiThread {
                compose.activity.setContent {
                    N88Theme(dark, accent.ordinal) {
                        Surface(Modifier.fillMaxSize()) {
                            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                                BadgePanel(BadgeStep.Searching) {}
                                BadgePanel(BadgeStep.Working(Work.UPLOADING, 42)) {}
                                PlaylistTicket(list.first()) {}
                                Segmented(listOf("Ruhig", "Normal", "Schnell"), 1) {}
                                NotePanel { SpaceBar(0.6f, fits = true); SpaceBar(0.9f, fits = false) }
                                PrimaryButton("Badge aktualisieren", icon = AppIcons.Upload, onClick = {})
                                PrimaryButton("Nichts zu ändern", enabled = false, onClick = {})
                            }
                        }
                    }
                }
            }
            settle()
            capture("parts-${accent.name.lowercase()}-${if (dark) "dark" else "light"}")
        }
    }
}

/** Choices that only show up in some states: the edge of a small picture, and a missing own one. */
class ChoicesScreensTest : ScreenPictures(firstNumber = 150) {
    @Test
    fun parts() {
        for (dark in listOf(false, true)) {
            compose.runOnUiThread {
                compose.activity.setContent {
                    N88Theme(dark, ink = Ink.WHITE, accent = 0xFFF2C14E.toInt()) {
                        Surface(Modifier.fillMaxSize()) {
                            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                                PaperCard { FillRow(Crop(fill = 0xFFB5C7E3.toInt()), null) {} }
                                PaperCard { FillRow(Crop(fill = 0), null) {} }
                                PrimaryButton("Weiß auf hell", onClick = {})
                            }
                        }
                    }
                }
            }
            settle()
            capture("choices-${if (dark) "dark" else "light"}")
        }
    }

    /** A single photo has no display time, neither in the playlist nor in its editor. */
    @Test
    fun singlePhoto() {
        seed()
        runBlocking { app.playlists.addMedia(app.playlists.create("Ein Foto"), listOf(picture(3))) }
        settle { compose.onAllNodesWithText("Ein Foto").fetchSemanticsNodes().isNotEmpty() }
        capture("single-start")
        open("Ein Foto"); capture("single-playlist")
        preview("single-preview"); back()
        open("Foto"); capture("single-photo")
        for (dark in listOf(false, true)) {
            runBlocking { app.settings.setTheme(if (dark) ThemeMode.DARK else ThemeMode.LIGHT) }
            settle()
            moveAndCenter("single-photo-moved-${if (dark) "dark" else "light"}")
        }
    }

    /** A playlist of photos can really be made and played here. */
    @Test
    fun preview() {
        seed()
        for (dark in listOf(false, true)) {
            runBlocking { app.settings.setTheme(if (dark) ThemeMode.DARK else ThemeMode.LIGHT) }
            settle { compose.onAllNodesWithText("Herbst im Park").fetchSemanticsNodes().isNotEmpty() }
            open("Herbst im Park")
            val m = if (dark) "dark" else "light"
            // half way between the cover and the large circle
            compose.mainClock.autoAdvance = false
            compose.onNode(hasContentDescription("Vorschau abspielen")).performClick()
            repeat(12) { compose.mainClock.advanceTimeByFrame(); compose.waitForIdle() }
            capture("photos-preview-growing-$m")
            compose.mainClock.autoAdvance = true
            settle { compose.onAllNodesWithText("Braucht", substring = true).fetchSemanticsNodes().isNotEmpty() }
            capture("photos-preview-$m")
            compose.onNode(hasContentDescription("Stelle in der Playlist")).performSemanticsAction(SemanticsActions.SetProgress) { it(12_000f) }
            settle()
            compose.onNodeWithText("0:12").assertIsDisplayed()
            capture("photos-preview-second-$m")
            tap("Von vorn")
            compose.onNodeWithText("0:00").assertIsDisplayed()
            back()
            compose.onNodeWithText("Reihenfolge").assertIsDisplayed()
            back()
        }
    }

    /** A changed playlist: its older clip stays on the badge, or the changes go. */
    @Test
    fun olderVersion() {
        seed()
        settle { compose.onAllNodesWithText("Herbst im Park").fetchSemanticsNodes().isNotEmpty() }
        for (dark in listOf(false, true)) {
            val m = "older-${if (dark) "dark" else "light"}"
            runBlocking { app.settings.setTheme(if (dark) ThemeMode.DARK else ThemeMode.LIGHT) }
            settle()
            tap("Aufs Badge")
            compose.onNodeWithText("Wird aktualisiert").assertIsDisplayed()
            capture("$m-sync-new")
            open("Alte behalten")
            compose.onNodeWithText("Alte Version bleibt").assertIsDisplayed()
            compose.onNodeWithText("Nichts zu ändern").assertIsDisplayed()
            capture("$m-sync-old")
            back(); tap("Aufs Badge")
            compose.onNodeWithText("Alte Version bleibt").assertIsDisplayed()
            open("Neue Version")
            compose.onNodeWithText("1 wird aktualisiert").assertIsDisplayed()
            back()

            open("Herbst im Park"); tap("Mehr"); capture("$m-menu")
            open("Änderungen verwerfen")
            capture("$m-discarded")
            compose.onNodeWithText("2\u00a0Fotos").assertIsDisplayed()
            compose.onNodeWithText("Auf dem Badge").assertIsDisplayed()
            open("Rückgängig")
            compose.onNodeWithText("3\u00a0Fotos").assertIsDisplayed()
            compose.onNodeWithText("Geändert").assertIsDisplayed()
            back()
        }
    }

    private fun preview(name: String) {
        tap("Vorschau abspielen")
        settle { compose.onAllNodesWithText("Braucht", substring = true).fetchSemanticsNodes().isNotEmpty() }
        capture(name)
    }

    @Test
    fun ownBadgePicture() {
        seed()
        runBlocking {
            app.playlists.covers.save(Covers.BADGE, Bitmap.createBitmap(300, 300, Bitmap.Config.ARGB_8888).also { paint(it, 3) })
            app.settings.setBadgePicture(1)
            app.settings.setAccent(0xFFF2C14E.toInt())
            app.settings.setInk(Ink.WHITE)
        }
        settle { compose.onAllNodesWithText("Alle").fetchSemanticsNodes().isNotEmpty() }
        capture("own-start")
        tap("Einstellungen"); capture("own-settings")
        open("N88"); capture("own-badge-settings")
        open("Titelbild"); capture("own-badge-settings-cover")
        assertTrue(runBlocking { app.settings.badgeImage.first() } == BadgeImage(BadgeLook.COVER, 1))
        // the message after deleting sits above the floating button
        tap("Zurück"); tap("Zurück")
        open("Geburtstag"); tap("Mehr"); open("Playlist löschen"); capture("own-start-undo")
    }
}

/** Sending a clip, in every state. Nothing is sent; the states are made up. */
class UploadScreensTest : ScreenPictures(firstNumber = 110) {
    @Test
    fun screens() {
        seed()
        val list = runBlocking { app.playlists.playlists.first() }
        val p = list.first { it.name == "Sommer am See" }
        val clips = runBlocking { app.playlists.badgeClips.first() }
        val files = listOf("v_100.avi", "v_200.avi", "ZRUN_0042.AVI").mapIndexed { i, n -> BrowseEntry(flags = 1, cluster = 0L, index = i, name = n) }
        val states = listOf(
            "rendering" to (UploadState.Rendering(p.entity.id, 37) to BadgeStep.Idle),
            "searching" to (UploadState.Transferring(p.entity.id, 7_700_000) to BadgeStep.Searching),
            "sending" to (UploadState.Transferring(p.entity.id, 7_700_000) to BadgeStep.Working(Work.UPLOADING, 42)),
            "choosing" to (UploadState.Choosing(p.entity.id, 7_500, BadgeSnapshot(2_870, files, 0L), CompletableDeferred()) to BadgeStep.Idle),
            "done" to (UploadState.Done(p.entity.id) to BadgeStep.Idle),
            "failed" to (UploadState.Failed(p.entity.id, Problem.NOT_FOUND) to BadgeStep.Idle),
            "lost" to (UploadState.Failed(p.entity.id, Problem.LOST) to BadgeStep.Idle),
        )
        for (dark in listOf(false, true)) for ((name, state) in states) {
            compose.runOnUiThread {
                compose.activity.setContent {
                    N88Theme(dark) {
                        Surface(Modifier.fillMaxSize()) { UploadContent(p, state.first, state.second, clips, {}, {}, {}, {}) }
                    }
                }
            }
            settle()
            capture("upload-$name-${if (dark) "dark" else "light"}")
        }
    }
}

/**
 * Draws the app's screens with made-up playlists and pictures, to check spacing and layout without a
 * phone. Runs only with -Pscreens; the pictures land in app/build/screens.
 */
@OptIn(ExperimentalRoborazziApi::class, ExperimentalTestApi::class)
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "w360dp-h780dp-xhdpi", sdk = [35])
abstract class ScreenPictures(firstNumber: Int = 0) {
    @get:Rule
    val compose = createAndroidComposeRule<MainActivity>()

    /** A screen that never comes to rest keeps the phone awake; say so after seconds, not a minute. */
    @Before
    fun idleSoon() = IdlingPolicies.setMasterPolicyTimeout(15, TimeUnit.SECONDS)

    protected val app get() = ApplicationProvider.getApplicationContext<N88App>().container
    private var shot = firstNumber

    protected fun tour(dark: Boolean) {
        seed()
        val problems = mutableListOf<String>()
        val m = if (dark) "dark" else "light"
        fun step(name: String, block: () -> Unit) {
            runCatching(block).onFailure { problems += "$name: ${it.message?.lineSequence()?.firstOrNull()}" }
        }
        runBlocking { app.settings.setTheme(if (dark) ThemeMode.DARK else ThemeMode.LIGHT) }
        step("$m start") {
            settle { compose.onAllNodesWithText("Sommer am See").fetchSemanticsNodes().isNotEmpty() }
            capture("$m-start")
            scrollDown(); capture("$m-start-down")
        }
        step("$m folder") {
            open("Geburtstage"); capture("$m-folder")
            open("Alle")
        }
        step("$m search") {
            compose.onNode(hasContentDescription("Suchen")).performClick(); settle()
            compose.onNode(hasSetTextAction()).performTextInput("Ge"); settle()
            capture("$m-search")
            compose.onNode(hasContentDescription("Suche schließen")).performClick(); settle()
        }
        step("$m sync") {
            tap("Aufs Badge"); capture("$m-sync")
            open("Sommer am See"); open("Geburtstag")
            bringIntoView("ZRUN_0042.AVI"); open("ZRUN_0042.AVI")
            capture("$m-sync-changes")
            scrollDown(); capture("$m-sync-changes-down")
            back()
        }
        step("$m playlist") {
            open("Sommer am See")
            capture("$m-playlist")
            scrollDown(); capture("$m-playlist-down")
        }
        step("$m preview") {
            // the made-up video cannot be read, so this one ends with the message
            compose.onNode(hasContentDescription("Vorschau abspielen")).performScrollTo().performClick()
            settle { compose.onAllNodesWithText("Das hat nicht geklappt", substring = true).fetchSemanticsNodes().isNotEmpty() }
            capture("$m-preview-failed")
            back()
        }
        step("$m photo") {
            open("Foto")
            capture("$m-photo")
            scrollDown(); capture("$m-photo-down")
            back()
        }
        step("$m video") {
            open("Video")
            capture("$m-video")
            scrollDown(); capture("$m-video-down")
            back()
        }
        step("$m selecting") {
            compose.onAllNodesWithText("Foto")[1].performScrollTo().performTouchInput { longClick() }; settle()
            capture("$m-selecting")
            back()
        }
        step("$m menu") {
            compose.onNode(hasContentDescription("Mehr")).performClick(); settle()
            capture("$m-menu")
            compose.onNodeWithText("Farbe").performClick(); settle()
            tap("Eigene Farbe"); capture("$m-mix")
            compose.onNode(hasSetTextAction()).performTextReplacement("8DAEC2")
            compose.onNodeWithText("Übernehmen").performClick(); settle()
            capture("$m-color")
            compose.onNodeWithText("Fertig").performClick(); settle()
        }
        step("$m undo") {
            open("Foto")
            compose.onNode(hasContentDescription("Entfernen")).performClick(); settle()
            capture("$m-undo")
            compose.onNodeWithText("Rückgängig").performClick(); settle()
        }
        step("$m back to start") { back() }
        step("$m empty") { open("Leer"); capture("$m-empty-playlist"); back() }
        step("$m badge") {
            open("N88")
            capture("$m-badge")
            bringIntoView("Alle Clips löschen")
            compose.onNodeWithText("Alle Clips löschen").performClick(); settle()
            capture("$m-badge-delete-all")
            compose.onNodeWithText("Behalten").performClick(); settle()
            back()
        }
        step("$m settings") {
            compose.onNode(hasContentDescription("Einstellungen")).performClick(); settle()
            capture("$m-settings")
            scrollDown(); capture("$m-settings-down")
            open("N88"); capture("$m-badge-settings"); back()
            open("So funktioniert das Badge"); capture("$m-intro"); scrollDown(); capture("$m-intro-down"); back()
            open("Datenschutz"); capture("$m-privacy"); scrollDown(); capture("$m-privacy-down"); back()
            open("Washi-Tape"); open("Punkte")
            compose.onNode(hasContentDescription("Rosé")).performClick(); settle()
            capture("$m-tape")
            runBlocking { app.settings.setTape(Tape.PLAIN); app.settings.setTapeColor(TapeColor.SAGE.ordinal) }
            back()
            back()
        }
        assertTrue(problems.joinToString("\n"), problems.isEmpty())
    }

    protected fun open(text: String) {
        val node = compose.onAllNodesWithText(text)[0]
        // only content that scrolls can be scrolled to; fixed buttons and tabs are clicked as they are
        runCatching { node.performScrollTo() }
        node.performClick()
        settle()
    }

    /** A list only holds the rows near the screen, so a row further down has to be scrolled to by its list. */
    protected fun bringIntoView(text: String) {
        val list = compose.onAllNodes(hasScrollAction())[0]
        list.performScrollToNode(hasText(text))
        settle()
        // the row may still be behind the floating button; a user scrolls on
        val button = compose.onAllNodesWithText("Neue Playlist").fetchSemanticsNodes().firstOrNull() ?: return
        val over = compose.onAllNodesWithText(text)[0].fetchSemanticsNode().boundsInRoot.bottom - button.boundsInRoot.top
        if (over > 0) list.performTouchInput { swipeUp(startY = centerY, endY = centerY - over - 100) }
        settle()
    }

    /** Drags the picture in an editor to the side and puts it back in the middle. */
    protected fun moveAndCenter(name: String) {
        val button = hasContentDescription("Zentrieren")
        compose.onNode(button).assertDoesNotExist()
        compose.onNode(hasContentDescription("Vorschau, so wie das Badge es zeigt")).performTouchInput { swipe(center, center - Offset(width / 4f, 0f)) }
        settle()
        capture(name)
        compose.onNode(button).performClick(); settle()
        compose.onNode(button).assertDoesNotExist()
    }

    protected fun tap(description: String) {
        compose.onNode(hasContentDescription(description)).performClick()
        settle()
    }

    protected fun seed() = runBlocking {
        val s = app.settings
        s.setWelcomeDone()
        s.setBadgeAddress("test-badge")
        s.setBadgeState(BadgeState(freeKib = 2_870, files = listOf("v_100.avi", "v_200.avi", "ZRUN_0042.AVI"), at = System.currentTimeMillis(), battery = 76))
        val pics = (0 until 6).map { picture(it) }
        val repo = app.playlists

        val leer = repo.create("Leer")
        val herbst = repo.create("Herbst im Park")
        repo.addMedia(herbst, pics.subList(2, 4))
        repo.markUploaded(repo.playlist(herbst).first()!!, "v_200.avi", 900_000)
        repo.addMedia(herbst, pics.subList(4, 5))
        repo.setColor(repo.playlist(herbst).first()!!.entity, 3)

        val geburtstag = repo.create("Geburtstag")
        repo.addMedia(geburtstag, pics.subList(0, 2))
        repo.setCover(geburtstag, Bitmap.createBitmap(256, 256, Bitmap.Config.ARGB_8888).also { paint(it, 4) })
        repo.setColor(repo.playlist(geburtstag).first()!!.entity, 1)

        val sommer = repo.create("Sommer am See")
        repo.addMedia(sommer, pics.subList(0, 4))
        app.database.playlists().insertItems(
            listOf(ItemEntity(playlistId = sommer, position = 4, uri = pics[5].toString(), kind = MediaKind.VIDEO, startMs = 0, endMs = 5_000, durationMs = 12_000)),
        )
        repo.markUploaded(repo.playlist(sommer).first()!!, "v_100.avi", 1_400_000)
        val geburtstage = repo.createFolder("Geburtstage")
        val reisen = repo.createFolder("Reisen")
        repo.setFolder(geburtstag, geburtstage)
        repo.setFolder(sommer, reisen)
        check(leer > 0)
    }

    /** A soft gradient with a few circles, saved as a file the app can open like a gallery picture. */
    protected fun picture(i: Int): Uri {
        val b = Bitmap.createBitmap(1200, 900, Bitmap.Config.ARGB_8888)
        paint(b, i)
        val f = File(ApplicationProvider.getApplicationContext<N88App>().filesDir, "pics/$i.png").apply { parentFile!!.mkdirs() }
        f.outputStream().use { b.compress(Bitmap.CompressFormat.PNG, 100, it) }
        return Uri.fromFile(f)
    }

    protected fun paint(b: Bitmap, i: Int) {
        val colors = intArrayOf(0xFF33483D.toInt(), 0xFF789487.toInt(), 0xFFD6C9B6.toInt(), 0xFF633B54.toInt(), 0xFFF5F1E8.toInt())
        val c = Canvas(b)
        val p = Paint(Paint.ANTI_ALIAS_FLAG)
        p.shader = LinearGradient(0f, 0f, b.width.toFloat(), b.height.toFloat(), colors[i % 5], colors[(i + 2) % 5], Shader.TileMode.CLAMP)
        c.drawRect(0f, 0f, b.width.toFloat(), b.height.toFloat(), p)
        p.shader = null
        p.color = colors[(i + 4) % 5]
        c.drawCircle(b.width * 0.62f, b.height * 0.45f, b.height * 0.22f, p)
        p.color = colors[(i + 1) % 5]
        c.drawCircle(b.width * 0.3f, b.height * 0.7f, b.height * 0.12f, p)
    }

    protected fun settle(until: (() -> Boolean)? = null) {
        if (until != null) compose.waitUntil(10_000, until)
        repeat(3) {
            Thread.sleep(150)
            compose.waitForIdle()
        }
    }

    protected fun back() {
        compose.runOnUiThread { compose.activity.onBackPressedDispatcher.onBackPressed() }
        settle()
    }

    protected fun scrollDown() {
        compose.onAllNodes(hasScrollAction())[0].performTouchInput { swipeUp() }
        settle()
    }

    protected fun capture(name: String) {
        shot++
        captureScreenRoboImage("build/screens/%02d-%s.png".format(shot, name))
    }
}
