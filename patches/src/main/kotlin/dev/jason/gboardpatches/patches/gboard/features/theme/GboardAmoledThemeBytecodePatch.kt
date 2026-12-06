package dev.jason.gboardpatches.patches.gboard.features.theme

import app.morphe.patcher.extensions.InstructionExtensions.addInstructions
import app.morphe.patcher.patch.bytecodePatch
import app.morphe.patcher.util.proxy.mutableTypes.MutableClass
import app.morphe.patcher.util.proxy.mutableTypes.MutableMethod
import com.android.tools.smali.dexlib2.AccessFlags
import dev.jason.gboardpatches.patches.gboard.shared.addHelperMethodIfMissing
import dev.jason.gboardpatches.patches.gboard.shared.findMutableMethodOrThrow
import dev.jason.gboardpatches.patches.gboard.shared.gboardPatchesExtensionCarrierPatch
import dev.jason.gboardpatches.patches.gboard.shared.generated.GboardVersionBindings
import dev.jason.gboardpatches.patches.gboard.shared.isFieldReference
import dev.jason.gboardpatches.patches.gboard.shared.isMethodReference
import dev.jason.gboardpatches.patches.gboard.shared.mutableClass
import dev.jason.gboardpatches.patches.gboard.shared.runtimeabi.RuntimeCallEmitter
import dev.jason.gboardpatches.patches.gboard.shared.runtimeabi.RuntimeCallId
import dev.jason.gboardpatches.patches.shared.Constants.COMPATIBILITY_GBOARD

private const val COLOR_GM3_SCRIM_FIELD = "Lrro;->V:I"
private const val APPLY_AMOLED_THEME_HELPER = "jasondevApplyAmoledTheme"

internal val gboardAmoledThemeBytecodePatch = bytecodePatch(
    description = "在 GM3 color token 計算管線注入 AMOLED 純黑覆寫邏輯。",
) {
    compatibleWith(COMPATIBILITY_GBOARD)
    dependsOn(gboardPatchesExtensionCarrierPatch)

    execute {
        val constructorTarget = GboardVersionBindings.amoledThemeColorTokenConstructor
        check(
            constructorTarget.returnType == "V" &&
                constructorTarget.parameterTypes == listOf("Landroid/content/Context;", "Z"),
        ) {
            "AMOLED theme color token constructor binding has an unexpected prototype"
        }

        val rmtClass = mutableClass(constructorTarget.ownerDescriptor)
        rmtClass.installAmoledThemeHelper()

        val constructorMethod = findMutableMethodOrThrow(constructorTarget)
        constructorMethod.injectAmoledThemeOverride()
    }
}

internal fun MutableClass.installAmoledThemeHelper() {
    addHelperMethodIfMissing(
        name = APPLY_AMOLED_THEME_HELPER,
        parameterTypes = emptyList(),
        returnType = "V",
        accessFlags = AccessFlags.PRIVATE.value or AccessFlags.FINAL.value,
        registerCount = 3,
        body = """
            :try_start_0
            iget-boolean v0, p0, Lrro;->a:Z

            if-nez v0, :cond_return

            ${RuntimeCallEmitter.invoke(RuntimeCallId.AMOLED_THEME_RUNTIME_IS_ACTIVE, "")}

            move-result v0

            if-eqz v0, :cond_return

            iget v1, p0, Lrro;->Q:I

            const/4 v0, 0x0

            ${RuntimeCallEmitter.invoke(RuntimeCallId.AMOLED_THEME_RUNTIME_ADJUST_COLOR, "v1, v0")}

            move-result v1

            iput v1, p0, Lrro;->Q:I

            iget v1, p0, Lrro;->I:I

            const/4 v0, 0x0

            ${RuntimeCallEmitter.invoke(RuntimeCallId.AMOLED_THEME_RUNTIME_ADJUST_COLOR, "v1, v0")}

            move-result v1

            iput v1, p0, Lrro;->I:I

            iget v1, p0, Lrro;->R:I

            const/4 v0, 0x0

            ${RuntimeCallEmitter.invoke(RuntimeCallId.AMOLED_THEME_RUNTIME_ADJUST_COLOR, "v1, v0")}

            move-result v1

            iput v1, p0, Lrro;->R:I

            iget v1, p0, Lrro;->S:I

            const/4 v0, 0x0

            ${RuntimeCallEmitter.invoke(RuntimeCallId.AMOLED_THEME_RUNTIME_ADJUST_COLOR, "v1, v0")}

            move-result v1

            iput v1, p0, Lrro;->S:I

            iget v1, p0, Lrro;->T:I

            const/4 v0, 0x0

            ${RuntimeCallEmitter.invoke(RuntimeCallId.AMOLED_THEME_RUNTIME_ADJUST_COLOR, "v1, v0")}

            move-result v1

            iput v1, p0, Lrro;->T:I

            iget v1, p0, Lrro;->U:I

            const/4 v0, 0x0

            ${RuntimeCallEmitter.invoke(RuntimeCallId.AMOLED_THEME_RUNTIME_ADJUST_COLOR, "v1, v0")}

            move-result v1

            iput v1, p0, Lrro;->U:I

            iget v1, p0, Lrro;->P:I

            const/4 v0, 0x0

            ${RuntimeCallEmitter.invoke(RuntimeCallId.AMOLED_THEME_RUNTIME_ADJUST_COLOR, "v1, v0")}

            move-result v1

            iput v1, p0, Lrro;->P:I

            iget v1, p0, Lrro;->G:I

            const/4 v0, 0x0

            ${RuntimeCallEmitter.invoke(RuntimeCallId.AMOLED_THEME_RUNTIME_ADJUST_COLOR, "v1, v0")}

            move-result v1

            iput v1, p0, Lrro;->G:I

            iget v1, p0, Lrro;->O:I

            const/4 v0, 0x1

            ${RuntimeCallEmitter.invoke(RuntimeCallId.AMOLED_THEME_RUNTIME_ADJUST_COLOR, "v1, v0")}

            move-result v1

            iput v1, p0, Lrro;->O:I

            iget v1, p0, Lrro;->J:I

            iget v0, p0, Lrro;->b:I

            ${RuntimeCallEmitter.invoke(RuntimeCallId.AMOLED_THEME_RUNTIME_BLEND_TEXT_COLOR, "v1, v0")}

            move-result v1

            iput v1, p0, Lrro;->J:I

            iget v1, p0, Lrro;->L:I

            iget v0, p0, Lrro;->b:I

            ${RuntimeCallEmitter.invoke(RuntimeCallId.AMOLED_THEME_RUNTIME_BLEND_TEXT_COLOR, "v1, v0")}

            move-result v1

            iput v1, p0, Lrro;->L:I

            iget v1, p0, Lrro;->m:I

            const/4 v0, 0x2

            ${RuntimeCallEmitter.invoke(RuntimeCallId.AMOLED_THEME_RUNTIME_ADJUST_COLOR, "v1, v0")}

            move-result v1

            iput v1, p0, Lrro;->m:I

            iget v1, p0, Lrro;->n:I

            iget v0, p0, Lrro;->b:I

            ${RuntimeCallEmitter.invoke(RuntimeCallId.AMOLED_THEME_RUNTIME_BLEND_TEXT_COLOR, "v1, v0")}

            move-result v1

            iput v1, p0, Lrro;->n:I

            :cond_return
            return-void
            :try_end_0
            .catch Ljava/lang/Throwable; {:try_start_0 .. :try_end_0} :catch_0

            :catch_0
            return-void
        """.trimIndent(),
    )
}

internal fun MutableMethod.injectAmoledThemeOverride() {
    val helperReference = "$definingClass->$APPLY_AMOLED_THEME_HELPER()V"
    val instructions = implementation?.instructions
        ?: error("No instructions in $definingClass->$name")

    if (instructions.any { it.isMethodReference(helperReference) }) {
        return
    }

    val targetIndex = instructions.indexOfFirst {
        it.isFieldReference(COLOR_GM3_SCRIM_FIELD)
    }
    check(targetIndex >= 0) {
        "Could not find $COLOR_GM3_SCRIM_FIELD write in $definingClass->$name"
    }

    addInstructions(
        targetIndex + 1,
        """
            invoke-direct {p0}, $helperReference
        """.trimIndent(),
    )
}
