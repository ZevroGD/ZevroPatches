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

/**
 * Routes the Paste command to the visible terminal when one is active. If the terminal or
 * Cordova clipboard bridge is unavailable, the original editor paste handler is allowed to run.
 */
val acodePasteIntoTerminalPatch = rawResourcePatch(
    name = "Paste into active terminal",
    description = "Sends the Paste quick-tool to the active terminal without switching focus to the code editor.",
) {
    compatibleWith(acodeCompatibility)

    execute {
        val file = resourceFile(MAIN_JS)
        val source = file.readText()

        val dispatchPattern = Regex(
            """case"command":\{let (\w+)="string"==typeof (\w+)\?\2:String\(null!=\2\?\2:""\);"""
        )
        val matches = dispatchPattern.findAll(source).toList()
        check(matches.size == 1) {
            "Expected one Acode command quick-tool dispatcher in main.js, found ${matches.size}."
        }

        val hook = """
            ;globalThis.__zevroPasteToActiveTerminal=function(){
                try{
                    const clipboard=globalThis.cordova&&globalThis.cordova.plugins&&globalThis.cordova.plugins.clipboard;
                    const terminalModule=globalThis.acode&&globalThis.acode.require&&globalThis.acode.require("terminal");
                    const terminals=terminalModule&&terminalModule.getAll&&terminalModule.getAll();
                    if(!clipboard||!clipboard.paste||!Array.isArray(terminals))return false;
                    const active=terminals.find(function(item){
                        const container=item&&item.container;
                        return !!(container&&container.getClientRects().length&&
                            globalThis.getComputedStyle(container).visibility!=="hidden");
                    });
                    const terminal=active&&active.component&&active.component.terminal;
                    if(!terminal||typeof terminal.paste!=="function"||typeof terminal.focus!=="function")return false;
                    clipboard.paste(function(value){
                        terminal.paste(value);
                        terminal.focus();
                    },function(error){console.error("Failed to read clipboard",error);});
                    return true;
                }catch(error){
                    console.error("Failed to paste into active terminal",error);
                    return false;
                }
            };
        """.trimIndent()

        val updated = hook + dispatchPattern.replace(source) { match ->
            val command = match.groupValues[1]
            match.value + "if($command===\"paste\"&&globalThis.__zevroPasteToActiveTerminal())return!0;"
        }

        file.writeText(updated)
    }
}
