package app.template.patches.organicmaps

import app.morphe.patcher.patch.document
import app.morphe.patcher.patch.listDecodableFiles
import app.morphe.patcher.patch.resourcePatch
import org.w3c.dom.Element

private const val APP_NAMESPACE = "http://schemas.android.com/apk/res-auto"

/**
 * Removes the Help button from Organic Maps' bottom map toolbar.
 *
 * The search button is also re-anchored to the start of the toolbar, since its
 * original constraint points to the Help button. Both portrait and landscape
 * layouts are handled when present.
 */
val organicMapsHideHelpButtonPatch = resourcePatch(
    name = "Hide Organic Maps help button",
    description = "Removes the Help button from the bottom map toolbar.",
) {
    compatibleWith(organicMapsCompatibility)

    execute {
        val layouts = listDecodableFiles("res/layout*/map_buttons_bottom.xml")
        check(layouts.isNotEmpty()) {
            "Could not find an Organic Maps bottom toolbar layout."
        }

        var removedButton = false

        layouts.forEach { path ->
            document(path).use { layout ->
                val includes = layout.getElementsByTagName("include")
                val elements = (0 until includes.length)
                    .mapNotNull { includes.item(it) as? Element }

                val help = elements.filter {
                    it.getAttribute("layout") == "@layout/map_buttons_help"
                }

                if (help.isNotEmpty()) {
                    help.forEach { include ->
                        include.parentNode.removeChild(include)
                        removedButton = true
                    }

                    val search = elements.firstOrNull {
                        it.getAttribute("layout") == "@layout/map_buttons_search_square"
                    }

                    check(search != null) {
                        "Found the Help button in $path, but could not find the Search button to re-anchor."
                    }

                    search.removeAttributeNS(APP_NAMESPACE, "layout_constraintStart_toEndOf")
                    search.setAttributeNS(
                        APP_NAMESPACE,
                        "app:layout_constraintStart_toStartOf",
                        "parent",
                    )
                }
            }
        }

        check(removedButton) {
            "Could not find the Organic Maps Help button include in any bottom toolbar layout."
        }
    }
}
