package app.template.patches.organicmaps

import app.morphe.patcher.patch.resourcePatch
import app.morphe.patcher.patch.resourceXmlOrNull

/**
 * Removes the Help button from the bottom map toolbar.
 *
 * The button is included from map_buttons_help.xml by both portrait and landscape
 * map_buttons_bottom layouts. Removing those include elements leaves Search,
 * Bookmarks and Menu untouched.
 *
 * No app version is pinned: this is a resource-only change against stable layout
 * resource names. If Organic Maps changes the layout structure, the patch fails
 * instead of silently claiming to have removed the button.
 */
val organicMapsHideHelpButtonPatch = resourcePatch(
    name = "Hide Organic Maps help button",
    description = "Removes the Help button from the bottom map toolbar.",
) {
    compatibleWith(organicMapsCompatibility)

    execute {
        var removedButton = false

        listOf(
            "res/layout/map_buttons_bottom.xml",
            "res/layout-land/map_buttons_bottom.xml",
        ).forEach { path ->
            resourceXmlOrNull(path)?.use { layout ->
                layout.root.elements("include")
                    .filter { it.attribute("layout") == "@layout/map_buttons_help" }
                    .toList()
                    .forEach {
                        it.remove()
                        removedButton = true
                    }
            }
        }

        check(removedButton) {
            "Could not find the Organic Maps Help button include in either map toolbar layout."
        }
    }
}
