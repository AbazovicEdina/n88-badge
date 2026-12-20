package dev.n88badge.app.data

/**
 * A colour setting is one number: the position of one of the app's own colours (0 and up), or a colour
 * the user mixed, as opaque ARGB. With full opacity that is always below zero, so the two never mix up.
 */
fun isOwnColor(choice: Int): Boolean = choice < 0

/** "#633B54" for a mixed colour, else the name of the preset in [names]. */
internal fun colorToText(choice: Int, names: List<String>): String =
    if (isOwnColor(choice)) "#%06X".format(choice and 0xFFFFFF) else names[choice.coerceIn(names.indices)]

/** The reverse of [colorToText]; the first preset for anything unknown. */
internal fun colorFromText(text: String?, names: List<String>): Int =
    parseHex(text?.takeIf { it.startsWith("#") }?.drop(1)) ?: names.indexOf(text).coerceAtLeast(0)

/** Six hex digits as an opaque colour, else null. */
fun parseHex(digits: String?): Int? =
    digits?.takeIf { it.length == 6 && it.all { c -> c.isDigit() || c.uppercaseChar() in 'A'..'F' } }?.toInt(16)?.or(0xFF shl 24)
