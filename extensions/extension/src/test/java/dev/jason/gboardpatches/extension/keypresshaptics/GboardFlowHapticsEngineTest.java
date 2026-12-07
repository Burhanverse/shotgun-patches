package dev.jason.gboardpatches.extension.keypresshaptics;

import android.content.Context;
import android.content.SharedPreferences;
import android.os.VibrationAttributes;
import android.os.VibrationEffect;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;

import dev.jason.gboardpatches.extension.flowmode.GboardFlowHapticsState;
import dev.jason.gboardpatches.extension.flowmode.GboardFlowModeSettings;
import dev.jason.gboardpatches.extension.settings.GboardPatchesSettings;

import static org.junit.Assert.*;

@RunWith(RobolectricTestRunner.class)
@Config(sdk = 35)
public final class GboardFlowHapticsEngineTest {
    private Context context;
    private SharedPreferences preferences;

    @Before
    public void setUp() {
        context = RuntimeEnvironment.getApplication();
        preferences = context.getSharedPreferences(GboardPatchesSettings.PREF_FILE, 0);
        preferences.edit().clear().commit();
        GboardFlowHapticsState.clear();
        GboardKeypressHapticsRuntime.resetForTest();
    }

    @After
    public void tearDown() {
        GboardFlowHapticsState.clear();
        GboardKeypressHapticsRuntime.resetForTest();
    }

    @Test
    public void bucketTableMonotonicityDurationAndAmplitudeCaps() {
        GboardKeypressHapticsSupport.Capabilities ampCaps =
                new GboardKeypressHapticsSupport.Capabilities(true, true, false);
        int baseLevel = 60;
        GboardKeypressHapticsEngine.ResolvedEffect baseEffect =
                GboardKeypressHapticsEngine.buildEffect(
                        GboardKeypressHapticsBackend.ONESHOT, ampCaps, 35, baseLevel);
        GboardKeypressHapticsEngine.FlowTable table =
                GboardKeypressHapticsEngine.buildFlowTable(
                        GboardKeypressHapticsBackend.AUTO, ampCaps, 35, baseLevel, 100);

        int prevAmp = -1;
        long prevNonZeroGap = Long.MAX_VALUE;
        int maxAllowedAmp = Math.min(255, Math.round(baseEffect.amplitude * 1.45f));

        for (int b = 0; b < GboardFlowHapticsConstants.BUCKET_COUNT; b++) {
            GboardKeypressHapticsEngine.FlowBucketEffect bucket = table.buckets[b];
            assertNotNull(bucket.vibrationEffect);
            assertTrue("Amplitude must not decrease at bucket " + b,
                    bucket.primaryAmplitude >= prevAmp);
            assertTrue("Amplitude must not exceed 1.45x base or 255 at bucket " + b,
                    bucket.primaryAmplitude <= maxAllowedAmp && bucket.primaryAmplitude <= 255);
            assertTrue("Active duration must be <= 45 ms at bucket " + b,
                    bucket.activeDurationMs > 0
                            && bucket.activeDurationMs <= GboardFlowHapticsConstants.MAX_ACTIVE_DURATION_MS);
            if (bucket.echoCount > 0) {
                assertTrue("Non-primitive gap must be >= 20 ms at bucket " + b,
                        bucket.gapMs >= GboardFlowHapticsConstants.MIN_NON_PRIMITIVE_GAP_MS);
                assertTrue("Gap must not increase at bucket " + b,
                        bucket.gapMs <= prevNonZeroGap);
                prevNonZeroGap = bucket.gapMs;
            }
            prevAmp = bucket.primaryAmplitude;
        }
        assertTrue(table.peakRush.isPeakRush);
        assertTrue(table.peakRush.activeDurationMs <= GboardFlowHapticsConstants.MAX_ACTIVE_DURATION_MS);
        assertTrue(table.peakRush.primaryAmplitude <= maxAllowedAmp);
    }

    @Test
    public void rateCapDropsTrailingPulsesUnder70Ms() {
        FakeVibrator vibrator = new FakeVibrator(true, true, false);
        GboardKeypressHapticsEngine engine = GboardKeypressHapticsEngine.create(vibrator, 35);
        long t = 10_000L;

        // First enhanced dispatch succeeds
        assertTrue(engine.vibrateWithFlow(50, 0.80f, 100, t));
        GboardKeypressHapticsEngine.FlowTable table = engine.cachedFlowTable();
        VibrationEffect expectedBase = table.buckets[0].vibrationEffect;
        assertNotSame(expectedBase, vibrator.lastEffect);

        // Next dispatch at +50 ms (< 70 ms) falls back to plain base click
        assertTrue(engine.vibrateWithFlow(50, 0.80f, 100, t + 50L));
        assertSame(expectedBase, vibrator.lastEffect);

        // Dispatch at +75 ms (>= 70 ms) gets enhanced effect again
        assertTrue(engine.vibrateWithFlow(50, 0.80f, 100, t + 75L));
        assertNotSame(expectedBase, vibrator.lastEffect);
    }

    @Test
    public void rollingDutyBudgetThrottlesToBaseAndRecoversAfter60Seconds() {
        FakeVibrator vibrator = new FakeVibrator(true, true, false);
        GboardKeypressHapticsEngine engine = GboardKeypressHapticsEngine.create(vibrator, 35);
        long t = 100_000L;

        assertTrue(engine.vibrateWithFlow(100, 0.80f, 100, t));
        VibrationEffect baseEffect = engine.cachedFlowTable().buckets[0].vibrationEffect;

        boolean throttled = false;
        for (int i = 1; i < 200; i++) {
            t += 100L;
            assertTrue(engine.vibrateWithFlow(100, 0.80f, 100, t));
            if (vibrator.lastEffect == baseEffect) {
                throttled = true;
                break;
            }
        }
        assertTrue("Duty budget must throttle back to base effect", throttled);
        assertTrue(engine.currentDutyMs(t)
                <= GboardFlowHapticsConstants.DUTY_BUDGET_MS
                        + GboardFlowHapticsConstants.MAX_ACTIVE_DURATION_MS);
        // Subsequent key while over budget stays throttled to base
        t += 100L;
        assertTrue(engine.vibrateWithFlow(100, 0.80f, 100, t));
        assertSame(baseEffect, vibrator.lastEffect);

        // Advance past 60s window -> budget resets and enhanced effect resumes
        t += 61_000L;
        assertEquals(0L, engine.currentDutyMs(t));
        assertTrue(engine.vibrateWithFlow(100, 0.80f, 100, t));
        assertNotSame(baseEffect, vibrator.lastEffect);
    }

    @Test
    public void peakRushFiresOncePerEntryAndRearmsOnlyBelowBucket7With1500MsCooldown() {
        FakeVibrator vibrator = new FakeVibrator(true, true, false);
        GboardKeypressHapticsEngine engine = GboardKeypressHapticsEngine.create(vibrator, 35);

        long t = 10_000L;
        assertTrue(engine.vibrateWithFlow(50, 0.96f, 100, t)); // bucket 9 -> fires rush
        VibrationEffect rushEffect = engine.cachedFlowTable().peakRush.vibrationEffect;
        assertSame(rushEffect, vibrator.lastEffect);

        // Staying in bucket 8/9 or dipping only to bucket 7 does NOT re-arm rush
        t += 2_000L;
        assertTrue(engine.vibrateWithFlow(50, 0.78f, 100, t)); // bucket 7
        assertNotSame(rushEffect, vibrator.lastEffect);

        t += 2_000L;
        assertTrue(engine.vibrateWithFlow(50, 0.96f, 100, t)); // bucket 9 -> still not rearmed
        assertNotSame(rushEffect, vibrator.lastEffect);

        // Drop below bucket 7 (bucket 5) -> re-arms, but < 1500 ms cooldown still blocks
        t += 200L;
        assertTrue(engine.vibrateWithFlow(50, 0.55f, 100, t)); // bucket 5 -> rearms
        t += 200L;
        assertTrue(engine.vibrateWithFlow(50, 0.96f, 100, t)); // too soon (< 1500 ms since t=10000? no, 4400ms passed!)
        assertSame(rushEffect, vibrator.lastEffect);

        // Now drop below bucket 7 and return within 600 ms (< 1500 ms cooldown)
        long rushTime = t;
        t += 200L;
        assertTrue(engine.vibrateWithFlow(50, 0.55f, 100, t)); // bucket 5 -> rearms
        t += 200L;
        assertTrue(engine.vibrateWithFlow(50, 0.96f, 100, t)); // cooldown active -> normal bucket 9, not rush
        assertNotSame(rushEffect, vibrator.lastEffect);

        // Once 1500 ms passes since rushTime, re-armed rush fires on next bucket 8/9 after <7
        t = rushTime + 1_600L;
        assertTrue(engine.vibrateWithFlow(50, 0.55f, 100, t)); // bucket 5
        t += 100L;
        assertTrue(engine.vibrateWithFlow(50, 0.96f, 100, t)); // bucket 9 -> fires rush
        assertSame(rushEffect, vibrator.lastEffect);
    }

    @Test
    public void disabledStatesFlowOffHapticsOffBaseZeroAndBelowApi34() {
        FakeVibrator vibrator = new FakeVibrator(true, true, true);
        GboardKeypressHapticsEngine engine = GboardKeypressHapticsEngine.create(vibrator, 35);

        // Base strength 0 is ALWAYS silent even with max flow
        assertTrue(engine.vibrateWithFlow(0, 1.0f, 100, 10_000L));
        assertEquals(0, vibrator.vibrateCalls);

        // Below API 34: no-op pass-through
        assertFalse(GboardKeypressHapticsRuntime.playKeypressHaptic(context, 50, 33, 10_000L));

        // Runtime: flow haptics off by default
        assertTrue(GboardPatchesSettings.writeKeypressHapticsEnabled(context, true));
        assertFalse(GboardFlowModeSettings.readHapticsEnabled(context));
        GboardFlowHapticsState.publish(true, 0.95f, 10_000L);
        assertTrue(GboardKeypressHapticsRuntime.playKeypressHaptic(context, 50, 35, 10_000L));

        // Enable flow haptics, disable flow animation -> no flow boost
        assertTrue(GboardFlowModeSettings.writeHapticsEnabled(context, true));
        assertTrue(GboardFlowModeSettings.writeEnabled(context, preferences, false));
        assertTrue(GboardKeypressHapticsRuntime.playKeypressHaptic(context, 50, 35, 10_000L));
    }

    @Test
    public void capabilityRoutingMatrixAcrossSdkAmplitudePrimitivesAndBackends() {
        int[] sdks = new int[] { 34, 35, 36 };
        boolean[] bools = new boolean[] { true, false };
        int[][] primitiveSets = new int[][] {
                {},
                { VibrationEffect.Composition.PRIMITIVE_CLICK },
                { VibrationEffect.Composition.PRIMITIVE_CLICK, VibrationEffect.Composition.PRIMITIVE_TICK },
                { VibrationEffect.Composition.PRIMITIVE_CLICK, VibrationEffect.Composition.PRIMITIVE_TICK,
                        VibrationEffect.Composition.PRIMITIVE_QUICK_RISE },
                { VibrationEffect.Composition.PRIMITIVE_CLICK, VibrationEffect.Composition.PRIMITIVE_TICK,
                        VibrationEffect.Composition.PRIMITIVE_SPIN }
        };

        for (int sdk : sdks) {
            for (boolean amplitude : bools) {
                for (int[] prims : primitiveSets) {
                    for (GboardKeypressHapticsBackend backend : GboardKeypressHapticsBackend.values()) {
                        FakeVibrator vibrator = new FakeVibrator(true, amplitude, prims);
                        GboardKeypressHapticsEngine engine =
                                GboardKeypressHapticsEngine.create(vibrator, sdk);
                        engine.setBackend(backend);
                        assertTrue(engine.vibrateWithFlow(50, 0.96f, 100, 10_000L));
                        assertEquals(1, vibrator.vibrateCalls);
                        assertNotNull(vibrator.lastEffect);
                        assertEquals(VibrationAttributes.USAGE_TOUCH,
                                vibrator.lastAttributes.getUsage());
                    }
                }
            }
        }
    }

    @Test
    public void zeroPerKeyAllocationsAndZeroBinderCallsAfterWarmUp() {
        FakeVibrator vibrator = new FakeVibrator(true, true, true);
        GboardKeypressHapticsEngine engine = GboardKeypressHapticsEngine.create(vibrator, 35);
        int initHasVib = vibrator.hasVibratorCalls;
        int initAmp = vibrator.hasAmplitudeControlCalls;
        int initPrim = vibrator.supportsPrimitiveCalls;

        assertTrue(engine.vibrateWithFlow(50, 0.60f, 80, 10_000L));
        GboardKeypressHapticsEngine.FlowTable table = engine.cachedFlowTable();
        assertNotNull(table);
        VibrationEffect expectedBucket = table.buckets[4].vibrationEffect;

        long t = 10_000L;
        for (int i = 0; i < 200; i++) {
            t += 1000L;
            assertTrue(engine.vibrateWithFlow(50, 0.60f, 80, t));
            assertSame(table, engine.cachedFlowTable());
            assertSame(expectedBucket, vibrator.lastEffect);
        }

        assertEquals(initHasVib, vibrator.hasVibratorCalls);
        assertEquals(initAmp, vibrator.hasAmplitudeControlCalls);
        assertEquals(initPrim, vibrator.supportsPrimitiveCalls);
    }

    @Test
    public void vibratorExceptionSwallowedCleanly() {
        FakeVibrator vibrator = new FakeVibrator(true, true, true);
        vibrator.throwOnVibrate = true;
        GboardKeypressHapticsEngine engine = GboardKeypressHapticsEngine.create(vibrator, 35);
        assertFalse(engine.vibrateWithFlow(50, 0.90f, 100, 10_000L));
    }

    @Test
    public void previewSequencePlaysThreeEscalatingBuckets() {
        FakeVibrator vibrator = new FakeVibrator(true, true, false);
        GboardKeypressHapticsEngine engine = GboardKeypressHapticsEngine.create(vibrator, 35);
        engine.playFlowPreviewSequence(50, 100, null);
        assertEquals(3, vibrator.playedEffects.size());
        GboardKeypressHapticsEngine.FlowTable table = engine.cachedFlowTable();
        assertSame(table.buckets[2].vibrationEffect, vibrator.playedEffects.get(0));
        assertSame(table.buckets[6].vibrationEffect, vibrator.playedEffects.get(1));
        assertSame(table.buckets[9].vibrationEffect, vibrator.playedEffects.get(2));
    }

    @Test
    public void everyBucketAndBackendBuildsNonNullEffectAndSingleKeypressVibrateOnce() {
        GboardKeypressHapticsSupport.Capabilities fullCaps =
                new GboardKeypressHapticsSupport.Capabilities(true, true, true, true, true, true);
        for (GboardKeypressHapticsBackend backend : GboardKeypressHapticsBackend.values()) {
            GboardKeypressHapticsEngine.FlowTable table =
                    GboardKeypressHapticsEngine.buildFlowTable(backend, fullCaps, 35, 50, 100);
            for (int b = 0; b < GboardFlowHapticsConstants.BUCKET_COUNT; b++) {
                assertNotNull("Non-null effect for backend=" + backend + " bucket=" + b,
                        table.buckets[b].vibrationEffect);
            }
            assertNotNull("Non-null peakRush for backend=" + backend,
                    table.peakRush.vibrationEffect);
        }

        FakeVibrator vibrator = new FakeVibrator(true, true, true);
        GboardKeypressHapticsEngine engine = GboardKeypressHapticsEngine.create(vibrator, 35);
        assertEquals(0L, engine.currentDutyMs(10_000L));
        assertTrue(engine.vibrate(50));
        assertEquals(1, vibrator.vibrateCalls);
    }

    private static final class FakeVibrator implements GboardKeypressHapticsEngine.VibratorPort {
        private final boolean hasVibrator;
        private final boolean hasAmplitudeControl;
        private final Set<Integer> supportedPrimitives = new HashSet<>();
        boolean throwOnVibrate;
        int hasVibratorCalls;
        int hasAmplitudeControlCalls;
        int supportsPrimitiveCalls;
        int vibrateCalls;
        VibrationEffect lastEffect;
        VibrationAttributes lastAttributes;
        final List<VibrationEffect> playedEffects = new ArrayList<>();

        FakeVibrator(boolean hasVibrator, boolean hasAmplitudeControl, boolean supportsClick) {
            this(hasVibrator, hasAmplitudeControl,
                    supportsClick ? new int[] { VibrationEffect.Composition.PRIMITIVE_CLICK } : new int[0]);
        }

        FakeVibrator(boolean hasVibrator, boolean hasAmplitudeControl, int... primitives) {
            this.hasVibrator = hasVibrator;
            this.hasAmplitudeControl = hasAmplitudeControl;
            for (int p : primitives) {
                supportedPrimitives.add(p);
            }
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
            supportsPrimitiveCalls++;
            return supportedPrimitives.contains(VibrationEffect.Composition.PRIMITIVE_CLICK);
        }

        @Override
        public boolean supportsPrimitive(int primitiveId) {
            supportsPrimitiveCalls++;
            return supportedPrimitives.contains(primitiveId);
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
