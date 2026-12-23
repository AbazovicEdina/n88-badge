package dev.n88badge.app

import android.content.Intent
import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.n88badge.app.data.Accent
import dev.n88badge.app.data.Ink
import dev.n88badge.app.data.ThemeMode
import dev.n88badge.app.gift.Gifts
import dev.n88badge.app.ui.AppRoot
import dev.n88badge.app.ui.theme.N88Theme

class MainActivity : ComponentActivity() {
    /** Counts gifts handed to this screen by other apps; the app shows each one when it comes. */
    private val giftsArrived = mutableIntStateOf(0)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // after a rotation the same intent comes again, but the gift was taken already
        if (savedInstanceState == null) takeGift(intent)
        enableEdgeToEdge()
        setContent {
            val mode by container.settings.theme.collectAsStateWithLifecycle(ThemeMode.SYSTEM)
            val dark = when (mode) {
                ThemeMode.SYSTEM -> isSystemInDarkTheme()
                ThemeMode.LIGHT -> false
                ThemeMode.DARK -> true
            }
            // status and navigation bar icons follow the app's theme, not only the system's
            DisposableEffect(dark) {
                val style = if (dark) SystemBarStyle.dark(Color.TRANSPARENT) else SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT)
                enableEdgeToEdge(statusBarStyle = style, navigationBarStyle = style)
                onDispose { }
            }
            val accent by container.settings.accent.collectAsStateWithLifecycle(Accent.PINE.ordinal)
            val ink by container.settings.ink.collectAsStateWithLifecycle(Ink.AUTO)
            N88Theme(dark = dark, accent = accent, ink = ink) { AppRoot(giftsArrived.intValue) }
        }
    }

    // public, so the screen tests can hand over a gift as another app would
    public override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        takeGift(intent)
    }

    private fun takeGift(intent: Intent?) {
        val uri = Gifts.uriOf(intent) ?: return
        container.gifts.receive(uri)
        giftsArrived.intValue++
    }
}
