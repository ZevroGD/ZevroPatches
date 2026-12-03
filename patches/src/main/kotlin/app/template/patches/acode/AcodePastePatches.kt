package app.template.patches.acode

import app.morphe.patcher.patch.rawResourcePatch
import app.morphe.patcher.patch.resourceFile

private const val MAIN_JS = "assets/www/build/main.js"

/**
 * Adds Paste to the default quick-tools row, migrates only an untouched old
 * default layout, and routes Paste to the active terminal when necessary.
 */
val acodePasteQuickToolPatch = rawResourcePatch(
    name = "Make Paste a default quick-tool",
    description = "Adds Paste to the default quick-tools layout, migrates the old default layout without changing custom layouts, and supports pasting into terminal tabs.",
) {
    compatibleWith(acodeCompatibility)

    execute {
        val file = resourceFile(MAIN_JS)
        var source = file.readText()

        // Update the app's built-in default layout.
        val defaultPattern = Regex("""quicktoolsItems:\[((?:\d+,){31})31\]""")
        val defaultMatches = defaultPattern.findAll(source).toList()
        check(defaultMatches.size == 1) {
            "Expected one Acode default quick-tool list in main.js, found ${defaultMatches.size}."
        }
        source = defaultPattern.replace(source) { match ->
            "quicktoolsItems:[${match.groupValues[1]}47]"
        }

        // Existing installs persist quicktoolsItems in settings.json. Move only
        // the exact stock layout; custom arrangements are left untouched.
        // The minified release bundle may rename the local variable used for the
        // loaded settings object, so match the assignment shape rather than
        // assuming that the variable is still named "settings". Inject after
        // every structured-clone assignment to this.value; this covers both
        // initial defaults and persisted settings without touching custom rows.
        val settingsAssignment = Regex("""this\.value\s*=\s*structuredClone\([^)]*\)""")
        val settingsMatches = settingsAssignment.findAll(source).toList()
        check(settingsMatches.isNotEmpty()) {
            "Expected at least one Acode settings assignment in main.js, found 0."
        }
        val migrate = """if(Array.isArray(this.value.quicktoolsItems)&&this.value.quicktoolsItems.length===32&&this.value.quicktoolsItems.slice(0,31).join(",")==="2,1,5,3,4,18,6,7,8,9,10,11,12,13,14,15,0,33,21,20,16,19,17,23,24,25,26,27,28,29,30"&&this.value.quicktoolsItems[31]===31)this.value.quicktoolsItems[31]=47;"""
        source = settingsAssignment.replace(source) { it.value + migrate }

        // Acode's editor handles the paste command itself. Its terminal view
        // needs the Cordova clipboard plugin and terminal's insertText route.
        val actionAnchor = Regex("""(function\s+actions\s*\(\s*action\s*,\s*value\s*\)\s*\{\s*setQuicktoolsUsed\(\)\s*;)""")
        val actionMatches = actionAnchor.findAll(source).toList()
        check(actionMatches.size == 1) {
            "Expected one Acode quick-tools action handler in main.js, found ${actionMatches.size}."
        }
        source = actionAnchor.replace(source) { match ->
            match.groupValues[1] + """if(action==="command"&&value==="paste"&&getActiveTerminalComponent())return pasteIntoTerminal();"""
        }

        val helperAnchor = Regex("""function\s+getActiveTerminalInput\s*\(\s*\)\s*\{[^}]*\}""")
        val helperMatches = helperAnchor.findAll(source).toList()
        check(helperMatches.size == 1) {
            "Expected one Acode active-terminal helper in main.js, found ${helperMatches.size}."
        }
        val terminalPaste = """
function pasteIntoTerminal(){const clipboard=globalThis.cordova?.plugins?.clipboard;if(!clipboard)return false;clipboard.paste((text)=>insertText(text),(error)=>console.error("Failed to read clipboard",error));return true;}
"""
        source = helperAnchor.replace(source) { it.value + terminalPaste }

        file.writeText(source)
    }
}
