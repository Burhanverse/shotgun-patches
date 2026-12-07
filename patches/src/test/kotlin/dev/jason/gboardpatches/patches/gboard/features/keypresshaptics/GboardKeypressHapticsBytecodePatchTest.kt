package dev.jason.gboardpatches.patches.gboard.features.keypresshaptics

import com.google.gson.JsonParser
import dev.jason.gboardpatches.patches.gboard.shared.generated.GboardVersionBindings
import dev.jason.gboardpatches.patches.gboard.shared.runtimeabi.RuntimeCallId
import java.nio.charset.StandardCharsets
import java.nio.file.Files
import java.nio.file.Path
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class GboardKeypressHapticsBytecodePatchTest {
    @Test
    fun `keypress haptics catalog declares flag and engine contributions`() {
        val catalog = JsonParser.parseString(
            Files.readString(root().resolve(CATALOG), StandardCharsets.UTF_8),
        ).asJsonObject
        val feature = catalog.getAsJsonArray("features")
            .map { it.asJsonObject }
            .single { it["feature_id"].asString == "keypress_haptics" }

        assertEquals("Keypress Vibration Intensity Control", feature["public_patch_name"].asString)
        assertEquals(KEYPRESS_HAPTICS_FEATURE_MARKER, feature["feature_marker"].asString)
        assertEquals("version-sensitive", feature["migration_scope"].asString)

        val contributions = feature.getAsJsonArray("contributions").map { it.asJsonObject }
        assertEquals(2, contributions.size)
        val engine = contributions.single { it["contribution_id"].asString == "keypress_haptics.engine" }
        assertEquals("dedicated_bytecode", engine["anchor_family_id"].asString)
        assertEquals(1410, engine["order"].asInt)
        assertEquals(
            listOf(
                "keypress_haptics_controller_context",
                "keypress_haptics_controller_oem_disabled",
                "keypress_haptics_format_strength_label",
                "keypress_haptics_play_strength",
                "keypress_haptics_reload_preferences",
                "keypress_haptics_system_kb_vibration_mode",
            ),
            engine.getAsJsonArray("required_bindings").map { it.asString },
        )
        assertEquals(
            listOf(
                RuntimeCallId.KEYPRESS_HAPTICS_RUNTIME_FORMAT_STRENGTH_LABEL.name,
                RuntimeCallId.KEYPRESS_HAPTICS_RUNTIME_PLAY_KEYPRESS_HAPTIC.name,
                RuntimeCallId.KEYPRESS_HAPTICS_RUNTIME_SHOULD_OVERRIDE_SYSTEM_KB_VIBRATION.name,
            ),
            engine.getAsJsonArray("runtime_calls").map { it.asString },
        )
    }

    @Test
    fun `reviewed bindings declare exact 1883 pxn and pxo targets`() {
        assertEquals("Lpxn;->c(Landroid/content/Context;)I",
            GboardVersionBindings.keypressHapticsSystemKbVibrationMode.reference)
        assertEquals("Lpxo;->i()V",
            GboardVersionBindings.keypressHapticsReloadPreferences.reference)
        assertEquals("Lpxo;->f(I)V",
            GboardVersionBindings.keypressHapticsPlayStrength.reference)
        assertEquals("Lpxo;->c(I)Ljava/lang/String;",
            GboardVersionBindings.keypressHapticsFormatStrengthLabel.reference)
        assertEquals("Lpxo;->h:Landroid/content/Context;",
            GboardVersionBindings.keypressHapticsControllerContext.reference)
        assertEquals("Lpxo;->m:Z",
            GboardVersionBindings.keypressHapticsControllerOemDisabled.reference)
    }

    @Test
    fun `bytecode patch source wires all four hooks idempotently and never mutates final m`() {
        val source = Files.readString(root().resolve(BYTECODE), StandardCharsets.UTF_8)
        assertTrue(source.contains("findMutableMethodOrNull"))
        assertTrue(source.contains("mutableClassOrNull"))
        assertTrue(source.contains("jasondevEffectiveOemDisabled"))
        assertTrue(source.contains("KEYPRESS_HAPTICS_RUNTIME_SHOULD_OVERRIDE_SYSTEM_KB_VIBRATION"))
        assertTrue(source.contains("KEYPRESS_HAPTICS_RUNTIME_PLAY_KEYPRESS_HAPTIC"))
        assertTrue(source.contains("KEYPRESS_HAPTICS_RUNTIME_FORMAT_STRENGTH_LABEL"))
        val systemBlock = source.substringBeforeLast(":gboard_patches_haptics_stock_mode")
        assertTrue(systemBlock.contains("const/4 v0, 0x1"))
        assertFalse(systemBlock.contains("const/4 v0, 0x0"))
        assertFalse(source.contains("iput-boolean"))
    }

    private fun root(): Path {
        val working = Path.of("").toAbsolutePath().normalize()
        return generateSequence(working) { it.parent }
            .first { Files.isRegularFile(it.resolve("settings.gradle.kts")) }
    }

    private companion object {
        const val CATALOG = "patches/src/main/resources/gboard/gboard-port-product-catalog.json"
        const val BYTECODE =
            "patches/src/main/kotlin/dev/jason/gboardpatches/patches/gboard/features/keypresshaptics/GboardKeypressHapticsBytecodePatch.kt"
    }
}
