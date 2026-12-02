package app.template.patches.acode

import app.morphe.patcher.patch.rawResourcePatch
import app.morphe.patcher.patch.resourceFile

private const val MAIN_JS = "assets/www/build/main.js"

/**
 * Makes Paste (quick-tool item 47) part of the default quick-tool layout instead of item 31.
 * Existing user layouts are stored in settings and are intentionally left untouched.
 */
val acodePasteDefaultQuickToolPatch = rawResourcePatch(
    name = "Make Paste a default quick-tool",
    description = "Replaces the last default quick-tool slot with Paste. Existing customized layouts are unchanged.",
) {
    compatibleWith(acodeCompatibility)

    execute {
        val file = resourceFile(MAIN_JS)
        val source = file.readText()
        val pattern = Regex("""quicktoolsItems:\[((?:\d+,){31})31\]""")
        val matches = pattern.findAll(source).toList()

        check(matches.size == 1) {
            "Expected one Acode default quick-tool list in main.js, found ${matches.size}."
        }

        val updated = pattern.replace(source) { match ->
            "quicktoolsItems:[${match.groupValues[1]}47]"
        }
        file.writeText(updated)
    }
}

