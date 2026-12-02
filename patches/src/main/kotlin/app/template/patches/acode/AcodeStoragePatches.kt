package app.template.patches.acode

import app.morphe.patcher.Fingerprint
import app.morphe.patcher.methodCall
import app.morphe.patcher.patch.bytecodePatch
import app.morphe.patcher.patch.document
import app.morphe.patcher.patch.resourcePatch
import app.morphe.patcher.util.addMethod
import app.morphe.patcher.util.registersUsed
import com.android.tools.smali.dexlib2.AccessFlags
import app.morphe.patcher.extensions.InstructionExtensions.replaceInstruction

private const val PROVIDER = "Lcom/foxdebug/acode/rk/exec/terminal/AlpineDocumentProvider;"
private const val ANDROID_NAMESPACE = "http://schemas.android.com/apk/res/android"

private object AcodeDeleteDocumentFingerprint : Fingerprint(
    definingClass = PROVIDER,
    name = "deleteDocument",
    returnType = "V",
    parameters = listOf("Ljava/lang/String;"),
    filters = listOf(
        methodCall(
            definingClass = "Ljava/io/File;",
            name = "delete",
            returnType = "Z",
        ),
    ),
)

/**
 * Deletes non-empty directories recursively. Symbolic links are unlinked rather than traversed.
 * This targets the Cordova-based released Acode 1.13.5 provider.
 */
val acodeRecursiveFolderDeletionPatch = bytecodePatch(
    name = "Delete non-empty folders",
    description = "Allows Acode's Alpine file manager to delete non-empty folders recursively without following symbolic links.",
) {
    compatibleWith(acodeCompatibility)

    execute {
        val deleteCall = AcodeDeleteDocumentFingerprint.instructionMatches.single()
        val fileRegister = deleteCall.instruction.registersUsed.single()

        AcodeDeleteDocumentFingerprint.method.replaceInstruction(
            deleteCall.index,
            "invoke-static { v$fileRegister }, $PROVIDER->deleteRecursive(Ljava/io/File;)Z",
        )

        mutableClassDefBy(PROVIDER).addMethod(
            name = "deleteRecursive",
            accessFlags = listOf(AccessFlags.PRIVATE, AccessFlags.STATIC),
            returnType = "Z",
            parameters = listOf("Ljava/io/File;"),
            smali = """
                invoke-virtual {p0}, Ljava/io/File;->toPath()Ljava/nio/file/Path;
                move-result-object v0
                invoke-static {v0}, Ljava/nio/file/Files;->isSymbolicLink(Ljava/nio/file/Path;)Z
                move-result v0
                if-nez v0, :delete
                invoke-virtual {p0}, Ljava/io/File;->isDirectory()Z
                move-result v0
                if-eqz v0, :delete
                invoke-virtual {p0}, Ljava/io/File;->listFiles()[Ljava/io/File;
                move-result-object v1
                if-eqz v1, :delete
                const/4 v2, 0x0
                array-length v3, v1
                :loop
                if-ge v2, v3, :delete
                aget-object v4, v1, v2
                invoke-static {v4}, $PROVIDER->deleteRecursive(Ljava/io/File;)Z
                add-int/lit8 v2, v2, 0x1
                goto :loop
                :delete
                invoke-virtual {p0}, Ljava/io/File;->delete()Z
                move-result v0
                return v0
            """.trimIndent(),
        )
    }
}

/**
 * Declares all-files access. Android still requires the user to grant the special access manually.
 */
val acodeManageAllFilesPermissionPatch = resourcePatch(
    name = "Declare all-files access",
    description = "Adds the MANAGE_EXTERNAL_STORAGE permission. All-files access must still be enabled in Android settings.",
) {
    compatibleWith(acodeCompatibility)

    execute {
        document("AndroidManifest.xml").use { manifest ->
            val root = manifest.documentElement
            val permissions = root.getElementsByTagName("uses-permission")
            val alreadyDeclared = (0 until permissions.length).any { index ->
                val element = permissions.item(index) as? org.w3c.dom.Element
                element?.getAttributeNS(ANDROID_NAMESPACE, "name") ==
                    "android.permission.MANAGE_EXTERNAL_STORAGE"
            }

            if (!alreadyDeclared) {
                val permission = manifest.createElement("uses-permission")
                permission.setAttributeNS(
                    ANDROID_NAMESPACE,
                    "android:name",
                    "android.permission.MANAGE_EXTERNAL_STORAGE",
                )
                root.insertBefore(permission, root.firstChild)
            }
        }
    }
}
