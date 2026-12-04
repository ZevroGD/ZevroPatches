package app.template.patches.duolingo

import app.morphe.patcher.extensions.InstructionExtensions.addInstructions
import app.morphe.patcher.patch.booleanOption
import app.morphe.patcher.patch.bytecodePatch
import app.morphe.patcher.patch.intOption

/**
 * Makes the Continue button of the lesson end screens appear sooner.
 *
 * Every lesson end screen (streak, friend streak, XP and so on) shows its buttons through `SessionEndButtonsFragment`.
 * Its view model builds a `DelaySessionEndCtaConfig` (`k3b`) per screen. While the config's first flag
 * (`shouldShowCtaAnimation`) is true, the buttons stay invisible until the screen calls `frz.b` when its own animation
 * is done, then fade in after the config's delay for the config's duration. With the flag false, the buttons are
 * simply visible from the start. That path already exists for screens that do not animate their buttons.
 *
 * Two hooks:
 * - `k3b.<init>`: clears the flag (option `showImmediately`) and replaces the delay (option `delayMs`).
 *   Only parameter registers are written, so no extra register is needed. The constructor has no locals.
 * - `hl3.t`: replaces the fade duration (option `fadeMs`). `hl3.t` is also called directly by the lesson summary
 *   screen and the Friends Quest intro, which start the fade themselves and ignore the flag, so for those screens
 *   the delay and duration are the only things this patch changes.
 *
 * What it leaves untouched: how long each screen's own animation takes, and the in-lesson buttons.
 */
val duolingoInstantSessionEndButtonsPatch = bytecodePatch(
    name = "Instant lesson end buttons",
    description = "Shows the Continue button of the lesson end screens right away, with an adjustable fade-in delay and duration.",
) {
    compatibleWith(duolingoCompatibility)

    val showImmediately by booleanOption(
        key = "showImmediately",
        default = true,
        title = "Show buttons immediately",
        description = "Shows the buttons from the start instead of waiting for each screen's animation to finish. " +
            "The delay and fade options below then only apply to screens that fade the buttons in themselves, " +
            "such as the lesson summary.",
    )

    val delayMs by intOption(
        key = "delayMs",
        default = 0,
        title = "Fade-in delay (ms)",
        description = "How long the buttons wait before they start to fade in. -1 keeps Duolingo's own delay.",
        validator = { it != null && it in -1..60_000 },
    )

    val fadeMs by intOption(
        key = "fadeMs",
        default = 0,
        title = "Fade-in duration (ms)",
        description = "How long the fade-in itself takes. 0 makes the buttons appear instantly. -1 keeps Duolingo's own duration.",
        validator = { it != null && it in -1..60_000 },
    )

    execute {
        val delay = delayMs ?: 0
        val fade = fadeMs ?: 0

        val constructorSmali = buildList {
            if (showImmediately != false) add("const/4 p5, 0x0")
            if (delay >= 0) add("const-wide/32 p1, 0x${delay.toString(16)}")
        }
        if (constructorSmali.isNotEmpty()) {
            SessionEndCtaConfigConstructorFingerprint.method.addInstructions(0, constructorSmali.joinToString("\n"))
        }

        if (fade >= 0) {
            SessionEndButtonsFadeFingerprint.method.addInstructions(0, "const-wide/32 p5, 0x${fade.toString(16)}")
        }
    }
}
