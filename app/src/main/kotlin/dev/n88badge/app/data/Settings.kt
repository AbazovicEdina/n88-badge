package dev.n88badge.app.data

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import dev.n88badge.protocol.Control
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

enum class ThemeMode { SYSTEM, LIGHT, DARK }

/** Colour of buttons and marks: dark green, sage or plum from the palette. */
enum class Accent { PINE, SAGE, PLUM }

/** Text and icons on the accent colour: whatever reads better there, or always light or dark. */
enum class Ink { AUTO, WHITE, BLACK }

/** The round picture that stands for the badge: a night over Seoul, the cover of what is on it, or an own one. */
enum class BadgeLook { SEOUL, COVER, OWN }

/** [ownAt]: when the own picture was saved; null while there is none. */
data class BadgeImage(val look: BadgeLook = BadgeLook.SEOUL, val ownAt: Long? = null)

/** Pattern of the washi tape on notes. */
enum class Tape { PLAIN, STRIPES, DOTS }

/** Colour of the washi tape: soft paper colours that go with the palette. */
enum class TapeColor { SAGE, SAND, ROSE, PLUM, SKY, BUTTER }

/** What the app last saw on the badge, kept across restarts. [battery] in percent, when the badge reported it. */
data class BadgeState(val freeKib: Long, val files: List<String>, val at: Long, val battery: Int? = null) {
    val batteryLow get() = battery != null && battery < LOW_BATTERY

    companion object {
        const val LOW_BATTERY = 20
    }
}

private val Context.dataStore by preferencesDataStore("settings")

/** Small settings that are not playlists. Stays on the phone. */
class Settings(private val context: Context) {
    private val themeKey = stringPreferencesKey("theme")
    private val badgeLanguageKey = intPreferencesKey("badge_language")
    private val badgeAddressKey = stringPreferencesKey("badge_address")
    private val welcomeDoneKey = booleanPreferencesKey("welcome_done")
    private val badgeFreeKey = longPreferencesKey("badge_free_kib")
    private val badgeFilesKey = stringPreferencesKey("badge_files")
    private val badgeSeenKey = longPreferencesKey("badge_seen_at")
    private val uploadRateKey = longPreferencesKey("upload_bytes_per_second")
    private val badgeBatteryKey = intPreferencesKey("badge_battery")
    private val accentKey = stringPreferencesKey("accent")
    private val tapeKey = stringPreferencesKey("tape")
    private val tapeColorKey = stringPreferencesKey("tape_color")
    private val badgeNameKey = stringPreferencesKey("badge_name")
    private val inkKey = stringPreferencesKey("accent_ink")
    private val badgeLookKey = stringPreferencesKey("badge_look")
    private val badgePictureKey = longPreferencesKey("badge_picture_at")
    private val giftsOnKey = booleanPreferencesKey("gifts_send")
    private val giftFromKey = stringPreferencesKey("gift_from")
    private val giftNumberKey = intPreferencesKey("gift_number")

    val theme: Flow<ThemeMode> = context.dataStore.data.map { p ->
        p[themeKey]?.let { runCatching { ThemeMode.valueOf(it) }.getOrNull() } ?: ThemeMode.SYSTEM
    }

    /** Menu language on the badge; English by default because the German translation there is poor. */
    val badgeLanguage: Flow<Int> = context.dataStore.data.map { it[badgeLanguageKey] ?: Control.LANGUAGE_ENGLISH }

    /** Bluetooth address of the paired badge; null until the first connection. */
    val badgeAddress: Flow<String?> = context.dataStore.data.map { it[badgeAddressKey] }

    /** The first-start screen was finished or skipped. */
    val welcomeDone: Flow<Boolean> = context.dataStore.data.map { it[welcomeDoneKey] ?: false }

    val badgeState: Flow<BadgeState?> = context.dataStore.data.map { p ->
        val free = p[badgeFreeKey] ?: return@map null
        BadgeState(free, p[badgeFilesKey].orEmpty().split('\n').filter { it.isNotEmpty() }, p[badgeSeenKey] ?: 0, p[badgeBatteryKey])
    }

    /** An [Accent] by its position, or a mixed colour (see [isOwnColor]). */
    val accent: Flow<Int> = context.dataStore.data.map { colorFromText(it[accentKey], ACCENTS) }
    val ink: Flow<Ink> = context.dataStore.data.map { p -> Ink.entries.firstOrNull { it.name == p[inkKey] } ?: Ink.AUTO }
    val tape: Flow<Tape> = context.dataStore.data.map { p -> Tape.entries.firstOrNull { it.name == p[tapeKey] } ?: Tape.PLAIN }
    /** A [TapeColor] by its position, or a mixed colour (see [isOwnColor]). */
    val tapeColor: Flow<Int> = context.dataStore.data.map { colorFromText(it[tapeColorKey], TAPE_COLORS) }

    /** Own name for the badge, shown instead of "Badge"; null when none was given. */
    val badgeName: Flow<String?> = context.dataStore.data.map { it[badgeNameKey] }

    val badgeImage: Flow<BadgeImage> = context.dataStore.data.map { p ->
        BadgeImage(BadgeLook.entries.firstOrNull { it.name == p[badgeLookKey] } ?: BadgeLook.SEOUL, p[badgePictureKey])
    }

    /** Measured speed of the last upload; about 18 KB/s before the first one. */
    val uploadRate: Flow<Long> = context.dataStore.data.map { it[uploadRateKey] ?: DEFAULT_UPLOAD_RATE }

    /** Whether this phone also sends gifts; off until the user turns it on. Receiving always works. */
    val giftsOn: Flow<Boolean> = context.dataStore.data.map { it[giftsOnKey] ?: false }

    /** The name last written as sender of a gift. */
    val giftFrom: Flow<String> = context.dataStore.data.map { it[giftFromKey] ?: "" }

    suspend fun setGiftsOn(on: Boolean) = context.dataStore.edit { it[giftsOnKey] = on }
    suspend fun setGiftFrom(name: String) = context.dataStore.edit { it[giftFromKey] = name.trim() }

    /** Numbers wrapped gifts: "Überraschung 1", "2" … never twice. */
    suspend fun nextGiftNumber(): Int {
        var n = 0
        context.dataStore.edit { n = (it[giftNumberKey] ?: 0) + 1; it[giftNumberKey] = n }
        return n
    }

    suspend fun setWelcomeDone() = context.dataStore.edit { it[welcomeDoneKey] = true }
    suspend fun setUploadRate(bytesPerSecond: Long) = context.dataStore.edit { it[uploadRateKey] = bytesPerSecond.coerceAtLeast(1_000) }
    suspend fun setBadgeState(state: BadgeState) = context.dataStore.edit {
        it[badgeFreeKey] = state.freeKib
        it[badgeFilesKey] = state.files.joinToString("\n")
        it[badgeSeenKey] = state.at
        // a badge that does not report its battery keeps the last known value out of sight
        if (state.battery == null) it.remove(badgeBatteryKey) else it[badgeBatteryKey] = state.battery
    }

    suspend fun setAccent(accent: Int) = context.dataStore.edit { it[accentKey] = colorToText(accent, ACCENTS) }
    suspend fun setInk(ink: Ink) = context.dataStore.edit { it[inkKey] = ink.name }
    suspend fun setTape(tape: Tape) = context.dataStore.edit { it[tapeKey] = tape.name }
    suspend fun setTapeColor(color: Int) = context.dataStore.edit { it[tapeColorKey] = colorToText(color, TAPE_COLORS) }
    suspend fun setBadgeLook(look: BadgeLook) = context.dataStore.edit { it[badgeLookKey] = look.name }

    /** An own badge picture was saved (see [Covers.BADGE]); it is shown from now on. */
    suspend fun setBadgePicture(at: Long) = context.dataStore.edit {
        it[badgePictureKey] = at
        it[badgeLookKey] = BadgeLook.OWN.name
    }
    suspend fun setBadgeName(name: String) = context.dataStore.edit {
        val n = name.trim().take(MAX_NAME)
        if (n.isEmpty()) it.remove(badgeNameKey) else it[badgeNameKey] = n
    }

    suspend fun setTheme(mode: ThemeMode) = context.dataStore.edit { it[themeKey] = mode.name }
    suspend fun setBadgeLanguage(code: Int) = context.dataStore.edit { it[badgeLanguageKey] = code }
    suspend fun setBadgeAddress(address: String?) = context.dataStore.edit {
        if (address == null) it.remove(badgeAddressKey) else it[badgeAddressKey] = address
    }

    private companion object {
        const val DEFAULT_UPLOAD_RATE = 18_000L
        const val MAX_NAME = 24
        val ACCENTS = Accent.entries.map { it.name }
        val TAPE_COLORS = TapeColor.entries.map { it.name }
    }
}
