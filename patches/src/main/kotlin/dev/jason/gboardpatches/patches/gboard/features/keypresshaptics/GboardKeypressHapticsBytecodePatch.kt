package dev.jason.gboardpatches.patches.gboard.features.keypresshaptics

import app.morphe.patcher.extensions.InstructionExtensions.addInstructions
import app.morphe.patcher.extensions.InstructionExtensions.instructions
import app.morphe.patcher.patch.bytecodePatch
import com.android.tools.smali.dexlib2.AccessFlags
import com.android.tools.smali.dexlib2.Opcode
import com.android.tools.smali.dexlib2.iface.instruction.formats.Instruction22c
import dev.jason.gboardpatches.patches.gboard.shared.addHelperMethodIfMissing
import dev.jason.gboardpatches.patches.gboard.shared.findMutableMethodOrNull
import dev.jason.gboardpatches.patches.gboard.shared.gboardPatchesExtensionCarrierPatch
import dev.jason.gboardpatches.patches.gboard.shared.generated.GboardVersionBindings
import dev.jason.gboardpatches.patches.gboard.shared.isFieldReference
import dev.jason.gboardpatches.patches.gboard.shared.isMethodReference
import dev.jason.gboardpatches.patches.gboard.shared.mutableClassOrNull
import dev.jason.gboardpatches.patches.gboard.shared.runtimeabi.RuntimeCallEmitter
import dev.jason.gboardpatches.patches.gboard.shared.runtimeabi.RuntimeCallId
import dev.jason.gboardpatches.patches.shared.Constants.COMPATIBILITY_GBOARD

private const val EFFECTIVE_OEM_DISABLED_HELPER = "jasondevEffectiveOemDisabled"

internal val gboardKeypressHapticsBytecodePatch = bytecodePatch(
    description = "Routes Android 14+ keypress haptics strength through the extension engine when enabled.",
) {
    compatibleWith(COMPATIBILITY_GBOARD)
    dependsOn(gboardPatchesExtensionCarrierPatch)

    execute {
        val overrideCall = RuntimeCallId.KEYPRESS_HAPTICS_RUNTIME_SHOULD_OVERRIDE_SYSTEM_KB_VIBRATION.encodedAbi
        val playCall = RuntimeCallId.KEYPRESS_HAPTICS_RUNTIME_PLAY_KEYPRESS_HAPTIC.encodedAbi
        val formatCall = RuntimeCallId.KEYPRESS_HAPTICS_RUNTIME_FORMAT_STRENGTH_LABEL.encodedAbi

        val systemModeMethod = findMutableMethodOrNull(
            GboardVersionBindings.keypressHapticsSystemKbVibrationMode,
        )
        if (systemModeMethod?.implementation != null &&
            systemModeMethod.instructions.none { it.isMethodReference(overrideCall) }
        ) {
            // 1 = Gboard-managed vibration mode; 2 = system ON, 3 = system OFF.
            systemModeMethod.addInstructions(
                0,
                """
                ${RuntimeCallEmitter.invoke(
                    RuntimeCallId.KEYPRESS_HAPTICS_RUNTIME_SHOULD_OVERRIDE_SYSTEM_KB_VIBRATION,
                    "p0",
                )}
                move-result v0
                if-eqz v0, :gboard_patches_haptics_stock_mode
                const/4 v0, 0x1
                return v0
                :gboard_patches_haptics_stock_mode
                nop
                """.trimIndent(),
            )
        }

        val controllerBinding = GboardVersionBindings.keypressHapticsReloadPreferences
        val controllerClass = mutableClassOrNull(controllerBinding.ownerDescriptor) ?: return@execute
        val contextField = GboardVersionBindings.keypressHapticsControllerContext
        val oemDisabledField = GboardVersionBindings.keypressHapticsControllerOemDisabled
        val helperRef = "${controllerClass.type}->$EFFECTIVE_OEM_DISABLED_HELPER(Z)Z"

        controllerClass.addHelperMethodIfMissing(
            name = EFFECTIVE_OEM_DISABLED_HELPER,
            parameterTypes = listOf("Z"),
            returnType = "Z",
            accessFlags = AccessFlags.PRIVATE.value or AccessFlags.SYNTHETIC.value,
            registerCount = 3,
            body = """
                if-eqz p1, :gboard_patches_haptics_not_disabled
                iget-object v0, p0, ${contextField.reference}
                ${RuntimeCallEmitter.invoke(
                    RuntimeCallId.KEYPRESS_HAPTICS_RUNTIME_SHOULD_OVERRIDE_SYSTEM_KB_VIBRATION,
                    "v0",
                )}
                move-result v0
                if-eqz v0, :gboard_patches_haptics_keep_disabled
                :gboard_patches_haptics_not_disabled
                const/4 v0, 0x0
                return v0
                :gboard_patches_haptics_keep_disabled
                return p1
            """.trimIndent(),
        )

        val reloadMethod = findMutableMethodOrNull(controllerBinding)
        if (reloadMethod?.implementation != null &&
            reloadMethod.instructions.none { it.isMethodReference(helperRef) }
        ) {
            val oemRead = reloadMethod.instructions.firstOrNull { instruction ->
                instruction.opcode == Opcode.IGET_BOOLEAN &&
                    instruction.isFieldReference(oemDisabledField.reference)
            }
            if (oemRead is Instruction22c) {
                val destReg = oemRead.registerA
                reloadMethod.addInstructions(
                    oemRead.location.index + 1,
                    """
                    invoke-direct {p0, v$destReg}, $helperRef
                    move-result v$destReg
                    """.trimIndent(),
                )
            }
        }

        val playMethod = findMutableMethodOrNull(GboardVersionBindings.keypressHapticsPlayStrength)
        if (playMethod?.implementation != null &&
            playMethod.instructions.none { it.isMethodReference(playCall) }
        ) {
            playMethod.addInstructions(
                0,
                """
                iget-object v0, p0, ${contextField.reference}
                ${RuntimeCallEmitter.invoke(
                    RuntimeCallId.KEYPRESS_HAPTICS_RUNTIME_PLAY_KEYPRESS_HAPTIC,
                    "v0, p1",
                )}
                move-result v0
                if-eqz v0, :gboard_patches_haptics_stock_play
                return-void
                :gboard_patches_haptics_stock_play
                nop
                """.trimIndent(),
            )
        }

        val formatMethod = findMutableMethodOrNull(
            GboardVersionBindings.keypressHapticsFormatStrengthLabel,
        )
        if (formatMethod?.implementation != null &&
            formatMethod.instructions.none { it.isMethodReference(formatCall) }
        ) {
            formatMethod.addInstructions(
                0,
                """
                iget-object v0, p0, ${contextField.reference}
                ${RuntimeCallEmitter.invoke(
                    RuntimeCallId.KEYPRESS_HAPTICS_RUNTIME_FORMAT_STRENGTH_LABEL,
                    "v0, p1",
                )}
                move-result-object v0
                if-eqz v0, :gboard_patches_haptics_stock_label
                return-object v0
                :gboard_patches_haptics_stock_label
                nop
                """.trimIndent(),
            )
        }
    }
}
