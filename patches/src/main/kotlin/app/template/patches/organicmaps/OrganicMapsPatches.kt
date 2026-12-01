package app.template.patches.organicmaps

import app.morphe.patcher.patch.document
import app.morphe.patcher.patch.listDecodableFiles
import app.morphe.patcher.patch.resourcePatch
import org.w3c.dom.Element

private const val ANDROID_NAMESPACE = "http://schemas.android.com/apk/res/android"

/**
 * Hides the Help button while preserving the bottom toolbar's constraint chain.
 *
 * The Help include must remain in the layout: Search, Bookmarks, and Menu are
 * positioned through a ConstraintLayout chain that includes the Help button.
 * Marking it GONE lets ConstraintLayout redistribute the remaining buttons.
 */
val organicMapsHideHelpButtonPatch = resourcePatch(
    name = "Hide Organic Maps help button",
    description = "Hides the Help button while keeping the bottom toolbar centered. Patching may erase saved bookmarks and downloaded maps; back up your Organic Maps data first.",
) {
    compatibleWith(organicMapsCompatibility)

    execute {
        val layouts = listDecodableFiles("res/layout*/map_buttons_bottom.xml")
        check(layouts.isNotEmpty()) {
            "Could not find an Organic Maps bottom toolbar layout."
        }

        var hiddenButton = false

        layouts.forEach { path ->
            document(path).use { layout ->
                val includes = layout.getElementsByTagName("include")
                val elements = (0 until includes.length)
                    .mapNotNull { includes.item(it) as? Element }

                elements
                    .filter { it.getAttribute("layout") == "@layout/map_buttons_help" }
                    .forEach { help ->
                        help.setAttributeNS(
                            ANDROID_NAMESPACE,
                            "android:visibility",
                            "gone",
                        )
                        hiddenButton = true
                    }
            }
        }

        check(hiddenButton) {
            "Could not find the Organic Maps Help button include in any bottom toolbar layout."
        }
    }
}
