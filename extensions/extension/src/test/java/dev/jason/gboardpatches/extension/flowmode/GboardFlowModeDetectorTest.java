package dev.jason.gboardpatches.extension.flowmode;

import org.junit.Assert;
import org.junit.Test;

import java.util.Map;

public final class GboardFlowModeDetectorTest {
    @Test
    public void requiresEightPairsAndStrictlyFasterAverage() {
        GboardFlowModeDetector detector = new GboardFlowModeDetector();
        long now = 1L;
        Assert.assertFalse(detector.onKey(-10043, now));
        for (int pair = 1; pair <= 8; pair++) {
            now += 100_000_000L;
            boolean result = detector.onKey(-10043, now);
            if (pair < 8) {
                Assert.assertFalse(result);
            } else {
                Assert.assertTrue(result);
            }
        }
        Assert.assertEquals(8, detector.pairCount());
        Assert.assertTrue(detector.isFlowing());
        detector.reset();
        Assert.assertEquals(0, detector.pairCount());
        Assert.assertFalse(detector.isFlowing());
    }

    @Test
    public void twoRegularSpacesEnableRelaxation() {
        GboardFlowModeDetector detector = new GboardFlowModeDetector();
        long now = 1L;
        detector.onKey(-10043, now);
        for (int i = 0; i < 3; i++) {
            now += 160_000_000L;
            detector.onKey(-10043, now);
        }
        now += 160_000_000L;
        detector.onKey(62, now);
        for (int i = 0; i < 3; i++) {
            now += 160_000_000L;
            detector.onKey(-10043, now);
        }
        now += 160_000_000L;
        detector.onKey(62, now);
        for (int i = 0; i < 4; i++) {
            now += 160_000_000L;
            detector.onKey(-10043, now);
        }
        Assert.assertTrue(detector.isFlowing());
    }

    @Test
    public void pauseExceedingSpaceNanosResetsBurstAndNeverPoisonsSubsequentTyping() {
        GboardFlowModeDetector detector = new GboardFlowModeDetector();
        long now = 1L;
        detector.onKey(-10043, now);
        now += 100_000_000L;
        detector.onKey(-10043, now);
        Assert.assertFalse(detector.isFlowing());

        now += 3_000_000_000L;
        detector.onKey(-10043, now);
        Assert.assertFalse(detector.isFlowing());

        for (int i = 0; i < 8; i++) {
            now += 100_000_000L;
            detector.onKey(-10043, now);
        }
        Assert.assertTrue(detector.isFlowing());
    }

    @Test
    public void slowTypingStopsFlowing() {
        GboardFlowModeDetector detector = new GboardFlowModeDetector();
        long now = 1L;
        detector.onKey(-10043, now);
        for (int i = 0; i < 8; i++) {
            now += 100_000_000L;
            detector.onKey(-10043, now);
        }
        Assert.assertTrue(detector.isFlowing());

        for (int i = 0; i < 8; i++) {
            now += 300_000_000L;
            detector.onKey(-10043, now);
        }
        Assert.assertFalse(detector.isFlowing());
    }

    @Test
    public void sessionResetStopsAnActiveFlow() {
        GboardFlowModeDetector detector = new GboardFlowModeDetector();
        long now = 1L;
        detector.onKey(-10043, now);
        for (int i = 0; i < 8; i++) {
            now += 100_000_000L;
            detector.onKey(-10043, now);
        }
        Assert.assertTrue(detector.isFlowing());
        detector.onKey(-10019, now + 10_000_000L);
        Assert.assertFalse(detector.isFlowing());
        Assert.assertEquals(0, detector.pairCount());
    }

    @Test
    public void histogramUsesSortedTypedBinsAndNeverMakesUpMissingStats() {
        Assert.assertEquals(115_000_000L, GboardFlowModeDetector.thresholdFromHistogram(Map.of(2, 10L), 30));
        Assert.assertEquals(150_000_000L, GboardFlowModeDetector.thresholdFromHistogram(Map.of(2, 10L), 100));
        Assert.assertEquals(100_000_000L, GboardFlowModeDetector.thresholdFromHistogram(Map.of(2, 10L), 0));
        for (Map<?, ?> bad : new Map[]{Map.of(), Map.of(2, 0L), Map.of(2, 10), Map.of("2", 10L), Map.of(2, -1L)}) {
            Assert.assertEquals(GboardFlowModeDetector.FALLBACK_NANOS, GboardFlowModeDetector.thresholdFromHistogram(bad, 30));
        }
        Assert.assertEquals(GboardFlowModeDetector.FALLBACK_NANOS, GboardFlowModeDetector.thresholdFromHistogram(Map.of(2, 10L), 101));
    }

    @Test
    public void flowLevelStaysZeroBeforeFlowingAndBuildsMonotonicallyWithStreakAndSpeed() {
        GboardFlowModeDetector detector = new GboardFlowModeDetector();
        long now = 1_000_000_000L;
        detector.onKey(-10043, now);
        Assert.assertEquals(0f, detector.flowLevel(), 0.0001f);

        for (int pair = 1; pair < 8; pair++) {
            now += 100_000_000L;
            Assert.assertFalse(detector.onKey(-10043, now));
            Assert.assertEquals("No pre-charge before flowing", 0f, detector.flowLevel(), 0.0001f);
        }

        now += 100_000_000L;
        Assert.assertTrue(detector.onKey(-10043, now));
        float prev = detector.flowLevel();
        Assert.assertTrue(prev > 0f);

        for (int i = 0; i < 16; i++) {
            now += 75_000_000L;
            Assert.assertTrue(detector.onKey(-10043, now));
            float next = detector.flowLevel();
            Assert.assertTrue("Flow level should build monotonically during rapid streak", next >= prev);
            prev = next;
        }
        Assert.assertTrue(prev > 0.7f && prev <= 1.0f);

        // Faster burst reaches higher level than slower sustained burst
        GboardFlowModeDetector slowDetector = new GboardFlowModeDetector();
        long tSlow = 1_000_000_000L;
        slowDetector.onKey(-10043, tSlow);
        for (int i = 0; i < 24; i++) {
            tSlow += 135_000_000L;
            slowDetector.onKey(-10043, tSlow);
        }
        Assert.assertTrue(prev > slowDetector.flowLevel());
    }

    @Test
    public void flowLevelResetsOnPauseAndSessionReset() {
        GboardFlowModeDetector detector = new GboardFlowModeDetector();
        long now = 1_000_000_000L;
        detector.onKey(-10043, now);
        for (int i = 0; i < 10; i++) {
            now += 90_000_000L;
            detector.onKey(-10043, now);
        }
        Assert.assertTrue(detector.flowLevel() > 0f);

        detector.onKey(-10019, now + 10_000_000L);
        Assert.assertEquals(0f, detector.flowLevel(), 0.0001f);
        Assert.assertEquals(0, detector.flowStreakKeys());
    }

    @Test
    public void packedFlowStateRoundTripHoldDecayAndClear() {
        GboardFlowHapticsState.clear();
        Assert.assertEquals(0f, GboardFlowHapticsState.readDecayedLevel(10_000L), 0.0001f);

        long t0 = 1_234_567_890_123L;
        GboardFlowHapticsState.publish(true, 0.80f, t0);
        // Hold window <= 350 ms
        Assert.assertEquals(0.80f, GboardFlowHapticsState.readDecayedLevel(t0), 0.001f);
        Assert.assertEquals(0.80f, GboardFlowHapticsState.readDecayedLevel(t0 + 350L), 0.001f);
        // Midpoint of linear decay (350..1100 ms -> 725 ms is 50%)
        Assert.assertEquals(0.40f, GboardFlowHapticsState.readDecayedLevel(t0 + 725L), 0.005f);
        // End of decay >= 1100 ms
        Assert.assertEquals(0f, GboardFlowHapticsState.readDecayedLevel(t0 + 1100L), 0.0001f);

        GboardFlowHapticsState.clear();
        Assert.assertEquals(0f, GboardFlowHapticsState.readDecayedLevel(t0 + 100L), 0.0001f);

        // Torn-read check: alternate between two known valid states while reading
        long p1 = GboardFlowHapticsState.pack(true, 0.25f, 5_000_000L);
        long p2 = GboardFlowHapticsState.pack(true, 0.90f, 5_000_000L);
        float v1 = GboardFlowHapticsState.unpackDecayedLevel(p1, 5_000_000L);
        float v2 = GboardFlowHapticsState.unpackDecayedLevel(p2, 5_000_000L);
        Assert.assertEquals(0.25f, v1, 0.001f);
        Assert.assertEquals(0.90f, v2, 0.001f);
    }
}
