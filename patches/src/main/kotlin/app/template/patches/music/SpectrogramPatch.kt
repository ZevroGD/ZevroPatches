package app.template.patches.music

import app.morphe.patcher.Fingerprint
import app.morphe.patcher.extensions.InstructionExtensions.addInstructions
import app.morphe.patcher.extensions.InstructionExtensions.replaceInstruction
import app.morphe.patcher.patch.AppTarget
import app.morphe.patcher.patch.Compatibility
import app.morphe.patcher.patch.bytecodePatch
import com.android.tools.smali.dexlib2.iface.Method
import com.android.tools.smali.dexlib2.iface.instruction.Instruction
import com.android.tools.smali.dexlib2.iface.instruction.ReferenceInstruction
import com.android.tools.smali.dexlib2.iface.instruction.formats.Instruction35c
import com.android.tools.smali.dexlib2.iface.instruction.formats.Instruction3rc
import com.android.tools.smali.dexlib2.iface.reference.MethodReference

private const val EXTENSION = "Lapp/zevro/extension/"
private const val AUDIO_TRACK = "Landroid/media/AudioTrack;"

private val musicCompatibility = Compatibility(
    name = "YouTube Music",
    packageName = "com.google.android.apps.youtube.music",
    targets = listOf(AppTarget(version = "9.35.54")),
)

private object MusicActivityOnCreateFingerprint : Fingerprint(
    definingClass = "Lcom/google/android/apps/youtube/music/activities/MusicActivity;",
    name = "onCreate",
    returnType = "V",
    parameters = listOf("Landroid/os/Bundle;"),
)

private fun Instruction.audioTrackCall(): MethodReference? =
    ((this as? ReferenceInstruction)?.reference as? MethodReference)
        ?.takeIf { it.definingClass == AUDIO_TRACK && it.name in setOf("write", "flush", "stop") }

private fun Method.usesAudio() =
    implementation?.instructions?.any { it.audioTrackCall() != null } == true

val musicSpectrogramPatch = bytecodePatch(
    name = "Spectrogram (experimental)",
    description = "Adds a button to the player's top bar that opens a live scrolling spectrogram page.",
) {
    compatibleWith(musicCompatibility)
    extendWith("extensions/spectrogram.mpe")

    execute {
        // AudioTrack is a framework class, so its calls can be found without obfuscated names.
        val classes = buildList {
            classDefForEach { classDef ->
                if (!classDef.type.startsWith(EXTENSION) && classDef.methods.any { it.usesAudio() }) add(classDef)
            }
        }
        var replaced = 0

        classes.forEach { classDef ->
            mutableClassDefBy(classDef).methods.filter { it.usesAudio() }.forEach { method ->
                method.implementation!!.instructions.toList().forEachIndexed { index, instruction ->
                    val reference = instruction.audioTrackCall() ?: return@forEachIndexed
                    val target = "${EXTENSION}Tap;->${reference.name}($AUDIO_TRACK" +
                        reference.parameterTypes.joinToString("") + ")" + reference.returnType

                    val smali = when (instruction) {
                        is Instruction35c -> {
                            val registers = listOf(
                                instruction.registerC, instruction.registerD, instruction.registerE,
                                instruction.registerF, instruction.registerG,
                            ).take(instruction.registerCount).joinToString { "v$it" }
                            "invoke-static { $registers }, $target"
                        }
                        is Instruction3rc -> {
                            val last = instruction.startRegister + instruction.registerCount - 1
                            "invoke-static/range { v${instruction.startRegister} .. v$last }, $target"
                        }
                        else -> return@forEachIndexed
                    }
                    method.replaceInstruction(index, smali)
                    replaced++
                }
            }
        }
        check(replaced > 0) { "No AudioTrack calls found." }

        MusicActivityOnCreateFingerprint.method.addInstructions(
            0,
            "invoke-static/range { p0 .. p0 }, ${EXTENSION}Spectrogram;->attach(Landroid/app/Activity;)V",
        )
    }
}
