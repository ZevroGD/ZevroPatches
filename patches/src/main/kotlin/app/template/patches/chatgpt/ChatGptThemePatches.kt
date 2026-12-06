package app.template.patches.chatgpt

import app.morphe.patcher.patch.resourceFile
import app.morphe.patcher.patch.resourcePatch
import app.morphe.patcher.patch.stringOption

private val HEX_COLOR = Regex("^#[0-9A-Fa-f]{6}$")

/** Valdi modules that hold the dark theme colors of the interface. */
private val THEME_MODULES = listOf(
    "oai_core",
    "valdi_ui_theme",
    "widgets",
    "dil_generated_components",
)

/** The dark grays ChatGPT's dark theme uses for its main backgrounds. */
private val BACKGROUND_COLORS = listOf("#212121", "#181818", "#131313", "#161616")

/** The dark gray ChatGPT's dark theme uses for raised surfaces such as cards, bubbles and borders. */
private val SURFACE_COLORS = listOf("#303030")

private fun isHexDigit(b: Byte): Boolean {
    val c = b.toInt().toChar()
    return c in '0'..'9' || c in 'a'..'f' || c in 'A'..'F'
}

/** Characters that may sit right before a color string that stands on its own, such as the 0x0e length prefix. */
private fun startsColorString(b: Byte): Boolean = when (b.toInt().toChar()) {
    '\u000e', '"', ' ', '(', ',', ':' -> true
    else -> false
}

/**
 * Replaces whole 7 character colors such as `#212121`. A color that is longer, such as `#21212180`, is left alone,
 * and so is one that is part of a longer word. The replacement has the same length, so the offsets stored in the
 * compiled modules stay valid.
 *
 * @return The new bytes and how many colors were replaced.
 */
internal fun recolor(data: ByteArray, replacements: Map<String, String>): Pair<ByteArray, Int> {
    val out = data.copyOf()
    var count = 0
    for ((from, to) in replacements) {
        require(from.length == 7 && to.length == 7) { "Colors must have exactly 7 characters" }
        if (from.equals(to, ignoreCase = true)) continue
        val needle = from.toByteArray(Charsets.US_ASCII)
        val target = to.toByteArray(Charsets.US_ASCII)
        var i = 1
        while (i <= out.size - needle.size) {
            var match = true
            for (k in needle.indices) {
                if (!out[i + k].toInt().toChar().equals(needle[k].toInt().toChar(), ignoreCase = true)) {
                    match = false
                    break
                }
            }
            val end = i + needle.size
            if (match && startsColorString(out[i - 1]) && (end >= out.size || !isHexDigit(out[end]))) {
                target.copyInto(out, i)
                count++
                i = end
            } else {
                i++
            }
        }
    }
    return out to count
}

/**
 * Recolors the dark theme of ChatGPT.
 *
 * ChatGPT draws most of its interface with Valdi, whose modules ship as zstd-compressed files in `assets`. The
 * colors of the theme are plain strings inside them. This patch unpacks the modules that hold the theme, swaps the
 * dark theme's gray strings for the colors from the options, and stores them again in a zstd frame of raw blocks.
 * Colors are replaced one string at a time, never moved, so every offset in the compiled code stays valid.
 *
 * The screens that are not built with Valdi (parts of the app drawn with Compose or the Android toolkit) keep their
 * own colors.
 */
val chatGptCustomDarkThemePatch = resourcePatch(
    name = "Custom dark theme",
    description = "Experimental. Replaces the dark gray backgrounds and surfaces of ChatGPT's dark theme with colors you choose, for example pure black. Screens that are not built with Valdi keep their colors.",
    default = false,
) {
    compatibleWith(chatGptCompatibility)

    val backgroundColor by stringOption(
        key = "backgroundColor",
        default = "#000000",
        title = "Background color",
        description = "Replaces the dark theme's main background grays (#212121, #181818, #131313, #161616). Use a 6 digit hex color, for example #000000 for pure black.",
        validator = { it != null && HEX_COLOR.matches(it) },
    )

    val surfaceColor by stringOption(
        key = "surfaceColor",
        default = "#1C1C1C",
        title = "Surface color",
        description = "Replaces the dark theme's raised surface gray (#303030): cards, message bubbles and borders. Use a 6 digit hex color.",
        validator = { it != null && HEX_COLOR.matches(it) },
    )

    execute {
        val replacements = buildMap {
            BACKGROUND_COLORS.forEach { put(it, backgroundColor!!) }
            SURFACE_COLORS.forEach { put(it, surfaceColor!!) }
        }

        var replaced = 0
        THEME_MODULES.forEach { module ->
            val file = resourceFile("assets/$module.valdimodule")
            val original = Zstd.decompress(file.readBytes())
            val (patched, count) = recolor(original, replacements)
            if (count > 0) {
                file.writeBytes(Zstd.storeRaw(patched))
                replaced += count
            }
        }

        check(replaced > 0) {
            "Found none of ChatGPT's dark theme colors. This version of the app is not supported."
        }
    }
}
