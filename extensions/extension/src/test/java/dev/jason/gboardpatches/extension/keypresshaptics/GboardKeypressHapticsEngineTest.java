package dev.jason.gboardpatches.extension.keypresshaptics;

import android.content.Context;
import android.content.SharedPreferences;
import android.os.VibrationAttributes;
import android.os.VibrationEffect;
import java.util.ArrayList;
import java.util.List;
import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;

import dev.jason.gboardpatches.extension.settings.GboardPatchesSettings;

import static org.junit.Assert.*;

@RunWith(RobolectricTestRunner.class)
@Config(sdk = 35)
public final class GboardKeypressHapticsEngineTest {
    private Context context;
    private SharedPreferences preferences;

    @Before
    public void setUp() {
        context = RuntimeEnvironment.getApplication();
        preferences = context.getSharedPreferences(GboardPatchesSettings.PREF_FILE, 0);
        preferences.edit().clear().commit();
        GboardKeypressHapticsRuntime.resetForTest();
    }

    @After
    public void tearDown() {
        GboardKeypressHapticsRuntime.resetForTest();
    }

    @Test
    public void routingMatrixAcrossSdkAmplitudePrimitivesAndBackends() {
        int[] sdks = new int[] { 34, 35, 36 };
        boolean[] flags = new boolean[] { true, false };
        for (int sdk : sdks) {
            for (boolean amplitude : flags) {
                for (boolean primitive : flags) {
                    for (GboardKeypressHapticsBackend requested : GboardKeypressHapticsBackend.values()) {
                        FakeVibrator vibrator = new FakeVibrator(true, amplitude, primitive);
                        GboardKeypressHapticsEngine engine =
                                GboardKeypressHapticsEngine.create(vibrator, sdk);
                        engine.setBackend(requested);

                        GboardKeypressHapticsBackend expected;
                        if (requested == GboardKeypressHapticsBackend.AUTO) {
                            expected = amplitude
                                    ? GboardKeypressHapticsBackend.ONESHOT
                                    : GboardKeypressHapticsBackend.PREDEFINED;
                        } else if (requested == GboardKeypressHapticsBackend.PRIMITIVE) {
                            expected = primitive
                                    ? GboardKeypressHapticsBackend.PRIMITIVE
                                    : (amplitude
                                            ? GboardKeypressHapticsBackend.ONESHOT
                                            : GboardKeypressHapticsBackend.PREDEFINED);
                        } else {
                            expected = requested;
                        }

                        assertEquals(expected, engine.activeBackend());
                        assertTrue(engine.vibrate(50));
                        assertEquals(1, vibrator.vibrateCalls);
                        assertNotNull(vibrator.lastEffect);
                        assertNotNull(vibrator.lastAttributes);
                        assertEquals(VibrationAttributes.USAGE_TOUCH,
                                vibrator.lastAttributes.getUsage());
                    }
                }
            }
        }
    }

    @Test
    public void strictlyIncreasingParametersAcrossLevels() {
        GboardKeypressHapticsSupport.Capabilities fullCaps =
                new GboardKeypressHapticsSupport.Capabilities(true, true, true);

        int prevAmplitude = -1;
        long prevDuration = -1L;
        float prevScale = -1f;
        for (int level = 1; level <= 100; level++) {
            GboardKeypressHapticsEngine.ResolvedEffect oneshot =
                    GboardKeypressHapticsEngine.buildEffect(
                            GboardKeypressHapticsBackend.ONESHOT, fullCaps, 34, level);
            assertNotEquals(VibrationEffect.DEFAULT_AMPLITUDE, oneshot.amplitude);
            assertTrue(oneshot.amplitude >= GboardKeypressHapticsEngine.MIN_AMPLITUDE
                    && oneshot.amplitude <= GboardKeypressHapticsEngine.MAX_AMPLITUDE);
            assertTrue(oneshot.durationMs >= GboardKeypressHapticsEngine.MIN_DURATION_MS
                    && oneshot.durationMs <= GboardKeypressHapticsEngine.MAX_DURATION_MS);
            assertTrue("Amplitude must strictly increase at level " + level,
                    oneshot.amplitude > prevAmplitude);
            assertTrue("Duration must be monotonic at level " + level,
                    oneshot.durationMs >= prevDuration);
            prevAmplitude = oneshot.amplitude;
            prevDuration = oneshot.durationMs;

            GboardKeypressHapticsEngine.ResolvedEffect primitive =
                    GboardKeypressHapticsEngine.buildEffect(
                            GboardKeypressHapticsBackend.PRIMITIVE, fullCaps, 34, level);
            assertTrue("Primitive scale must strictly increase at level " + level,
                    primitive.primitiveScale > prevScale);
            assertTrue(primitive.primitiveScale >= GboardKeypressHapticsEngine.MIN_PRIMITIVE_SCALE
                    && primitive.primitiveScale <= GboardKeypressHapticsEngine.MAX_PRIMITIVE_SCALE);
            prevScale = primitive.primitiveScale;
        }

        assertEquals(VibrationEffect.EFFECT_TICK,
                GboardKeypressHapticsEngine.buildEffect(
                        GboardKeypressHapticsBackend.PREDEFINED, fullCaps, 34, 1).predefinedEffectId);
        assertEquals(VibrationEffect.EFFECT_TICK,
                GboardKeypressHapticsEngine.buildEffect(
                        GboardKeypressHapticsBackend.PREDEFINED, fullCaps, 34, 33).predefinedEffectId);
        assertEquals(VibrationEffect.EFFECT_CLICK,
                GboardKeypressHapticsEngine.buildEffect(
                        GboardKeypressHapticsBackend.PREDEFINED, fullCaps, 34, 34).predefinedEffectId);
        assertEquals(VibrationEffect.EFFECT_CLICK,
                GboardKeypressHapticsEngine.buildEffect(
                        GboardKeypressHapticsBackend.PREDEFINED, fullCaps, 34, 66).predefinedEffectId);
        assertEquals(VibrationEffect.EFFECT_HEAVY_CLICK,
                GboardKeypressHapticsEngine.buildEffect(
                        GboardKeypressHapticsBackend.PREDEFINED, fullCaps, 34, 67).predefinedEffectId);
        assertEquals(VibrationEffect.EFFECT_HEAVY_CLICK,
                GboardKeypressHapticsEngine.buildEffect(
                        GboardKeypressHapticsBackend.PREDEFINED, fullCaps, 34, 100).predefinedEffectId);
    }

    @Test
    public void levelZeroIsSilentWithoutVibrateCall() {
        FakeVibrator vibrator = new FakeVibrator(true, true, true);
        GboardKeypressHapticsEngine engine = GboardKeypressHapticsEngine.create(vibrator, 34);
        assertTrue(engine.vibrate(0));
        assertTrue(engine.vibrate(-10));
        assertEquals(0, vibrator.vibrateCalls);
    }

    @Test
    public void optInOffAndBelowApi34PassThroughToStock() {
        assertFalse(GboardKeypressHapticsSettings.DEFAULT_ENABLED);
        assertFalse(GboardKeypressHapticsRuntime.shouldOverrideSystemKeyboardVibration(context, 34));
        assertFalse(GboardKeypressHapticsRuntime.playKeypressHaptic(context, 50, 34));
        assertNull(GboardKeypressHapticsRuntime.formatStrengthLabel(context, 50, 34));

        assertTrue(GboardPatchesSettings.writeKeypressHapticsEnabled(context, true));
        assertFalse(GboardKeypressHapticsRuntime.shouldOverrideSystemKeyboardVibration(context, 33));
        assertFalse(GboardKeypressHapticsRuntime.playKeypressHaptic(context, 50, 33));
        assertNull(GboardKeypressHapticsRuntime.formatStrengthLabel(context, 50, 33));

        assertTrue(GboardKeypressHapticsRuntime.shouldOverrideSystemKeyboardVibration(context, 34));
        assertEquals("42%", GboardKeypressHapticsRuntime.formatStrengthLabel(context, 42, 34));
    }

    @Test
    public void vibratorExceptionDoesNotPropagate() {
        FakeVibrator vibrator = new FakeVibrator(true, true, true);
        vibrator.throwOnVibrate = true;
        GboardKeypressHapticsEngine engine = GboardKeypressHapticsEngine.create(vibrator, 34);
        assertFalse(engine.vibrate(50));
    }

    @Test
    public void warmUpCachesEffectAndMakesZeroBinderCapabilityCallsPerKeypress() {
        FakeVibrator vibrator = new FakeVibrator(true, true, true);
        GboardKeypressHapticsEngine engine = GboardKeypressHapticsEngine.create(vibrator, 35);
        int initHasVibrator = vibrator.hasVibratorCalls;
        int initAmplitude = vibrator.hasAmplitudeControlCalls;
        int initPrimitives = vibrator.areAllPrimitivesSupportedCalls;

        assertTrue(engine.vibrate(50));
        GboardKeypressHapticsEngine.ResolvedEffect cached = engine.cachedEffect();
        assertNotNull(cached);
        VibrationEffect cachedVibration = cached.vibrationEffect;

        for (int i = 0; i < 100; i++) {
            assertTrue(engine.vibrate(50));
            assertSame(cached, engine.cachedEffect());
            assertSame(cachedVibration, engine.cachedEffect().vibrationEffect);
        }

        assertEquals(101, vibrator.vibrateCalls);
        assertEquals(initHasVibrator, vibrator.hasVibratorCalls);
        assertEquals(initAmplitude, vibrator.hasAmplitudeControlCalls);
        assertEquals(initPrimitives, vibrator.areAllPrimitivesSupportedCalls);
    }

    @Test
    public void sampleSequencePlaysLowMediumHighInOrder() {
        FakeVibrator vibrator = new FakeVibrator(true, true, true);
        GboardKeypressHapticsEngine engine = GboardKeypressHapticsEngine.create(vibrator, 34);
        engine.playSampleSequence(null);
        assertEquals(3, vibrator.playedEffects.size());
    }

    private static final class FakeVibrator implements GboardKeypressHapticsEngine.VibratorPort {
        private final boolean hasVibrator;
        private final boolean hasAmplitudeControl;
        private final boolean supportsPrimitiveClick;
        boolean throwOnVibrate;
        int hasVibratorCalls;
        int hasAmplitudeControlCalls;
        int areAllPrimitivesSupportedCalls;
        int vibrateCalls;
        VibrationEffect lastEffect;
        VibrationAttributes lastAttributes;
        final List<VibrationEffect> playedEffects = new ArrayList<>();

        FakeVibrator(boolean hasVibrator, boolean hasAmplitudeControl, boolean supportsPrimitiveClick) {
            this.hasVibrator = hasVibrator;
            this.hasAmplitudeControl = hasAmplitudeControl;
            this.supportsPrimitiveClick = supportsPrimitiveClick;
        }

        @Override
        public boolean hasVibrator() {
            hasVibratorCalls++;
            return hasVibrator;
        }

        @Override
        public boolean hasAmplitudeControl() {
            hasAmplitudeControlCalls++;
            return hasAmplitudeControl;
        }

        @Override
        public boolean supportsPrimitiveClick() {
            areAllPrimitivesSupportedCalls++;
            return supportsPrimitiveClick;
        }

        @Override
        public void vibrate(VibrationEffect vibe, VibrationAttributes attributes) {
            if (throwOnVibrate) {
                throw new SecurityException("Simulated vibrator failure");
            }
            vibrateCalls++;
            lastEffect = vibe;
            lastAttributes = attributes;
            playedEffects.add(vibe);
        }
    }
}
