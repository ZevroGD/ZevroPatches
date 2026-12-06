package app.template.patches.chatgpt

import app.morphe.patcher.patch.AppTarget
import app.morphe.patcher.patch.Compatibility

/**
 * Written against the decompiled source of ChatGPT 1.2026.335 (2633517). Most of the app's interface is built from
 * Valdi modules (the `.valdimodule` files in `assets`, zstd-compressed bundles of compiled TypeScript), and the module contents
 * change with every release, so the patch checks that it found something to change and fails loudly otherwise.
 */
internal val chatGptCompatibility = Compatibility(
    name = "ChatGPT",
    packageName = "com.openai.chatgpt",
    targets = listOf(AppTarget(version = "1.2026.335")),
)
