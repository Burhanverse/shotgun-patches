package dev.jason.gboardpatches.patches.gboard.registry

import dev.jason.gboardpatches.patches.gboard.features.closeproactivesuggestions.gboardCloseProactiveSuggestionsFeatureMarkerPatch
import dev.jason.gboardpatches.patches.gboard.features.closeproactivesuggestions.gboardCloseProactiveSuggestionsFlagValuePatch
import dev.jason.gboardpatches.patches.gboard.features.flowmode.gboardFlowModeFeatureMarkerPatch
import dev.jason.gboardpatches.patches.gboard.features.flowmode.gboardFlowModeGesturePatch
import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

class GboardRuntimePatchesContractTest {
    @Test
    fun `remaining features are independently published and enabled by default`() {
        val registrations = GboardPublishedPatchCatalog.morpheRegistrations
        val close = registrations.single { patch ->
            patch.name == "Close Proactive Suggestions"
        }
        val flow = registrations.single { patch ->
            patch.name == "Hyperspeed Typing Animation"
        }
        assertTrue(registrations.none { it.name == "Quick Insert" })

        assertSame(gboardCloseProactiveSuggestionsPatch, close)
        assertSame(gboardFlowModeAnimationPatch, flow)

        val generated = generatedPublishedPatches().associateBy { patch ->
            patch["name"].asString
        }
        assertTrue(generated.getValue(close.name!!)["use"].asBoolean)
        assertTrue(generated.getValue(flow.name!!)["use"].asBoolean)
    }

    @Test
    fun `each public patch owns only its feature marker and runtime contributions`() {
        assertTrue(gboardCloseProactiveSuggestionsPatch.dependencies.any { dependency ->
            dependency === gboardCloseProactiveSuggestionsFeatureMarkerPatch
        })
        assertTrue(gboardCloseProactiveSuggestionsPatch.dependencies.any { dependency ->
            dependency === gboardCloseProactiveSuggestionsFlagValuePatch
        })

        assertTrue(gboardFlowModeAnimationPatch.dependencies.any { dependency ->
            dependency === gboardFlowModeFeatureMarkerPatch
        })
        assertTrue(gboardFlowModeAnimationPatch.dependencies.any { dependency ->
            dependency === gboardFlowModeGesturePatch
        })
    }

    @Test
    fun `public descriptions match the requested bilingual product copy`() {
        assertEquals(
            "在主動建議列顯示關閉按鈕\n" +
                "Show a dismiss button in the proactive suggestions bar.",
            gboardCloseProactiveSuggestionsPatch.description,
        )
        assertEquals(
            "持續快速輸入時顯示動畫，並支援所有鍵盤\n" +
                "Show the animation during sustained fast typing with support for all keyboards.",
            gboardFlowModeAnimationPatch.description,
        )
    }
}
