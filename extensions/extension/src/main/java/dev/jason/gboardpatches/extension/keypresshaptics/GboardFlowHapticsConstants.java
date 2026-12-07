package dev.jason.gboardpatches.extension.keypresshaptics;

/**
 * Single constants table for Flow Mode haptics timing, bucket curve, safety caps, and preview.
 */
public final class GboardFlowHapticsConstants {
    public static final int BUCKET_COUNT = 10;

    // Decay timings (ms)
    public static final long HOLD_MS = 350L;
    public static final long DECAY_END_MS = 1100L;

    // Safety & comfort caps
    public static final long MIN_ENHANCED_INTERVAL_MS = 70L;
    public static final long MAX_ACTIVE_DURATION_MS = 45L;
    public static final long DUTY_WINDOW_MS = 60_000L;
    public static final int DUTY_BUCKET_MS = 1_000;
    public static final int DUTY_SLOTS = 60;
    public static final long DUTY_BUDGET_MS = 4_500L;

    // Peak rush trigger & cooldown
    public static final int PEAK_RUSH_MIN_BUCKET = 8;
    public static final int PEAK_RUSH_REARM_BELOW_BUCKET = 7;
    public static final long PEAK_RUSH_COOLDOWN_MS = 1_500L;

    // Bounds & gaps
    public static final float MAX_STRENGTH_MULTIPLIER = 1.45f;
    public static final long MIN_NON_PRIMITIVE_GAP_MS = 20L;
    public static final long MIN_NON_AMPLITUDE_GAP_MS = 30L;
    public static final long ECHO1_DURATION_MS = 6L;
    public static final long ECHO2_DURATION_MS = 5L;
    public static final long NON_AMPLITUDE_ECHO_DURATION_MS = 8L;

    // Live slider preview
    public static final int[] PREVIEW_BUCKETS = new int[] { 2, 6, 9 };
    public static final long PREVIEW_STEP_DELAY_MS = 240L;
    public static final int PREVIEW_BASE_LEVEL = 50;

    // Bucket thresholds over effectiveFlow in [0, 1]
    public static final float[] BUCKET_THRESHOLDS = new float[] {
        0.00f, 0.01f, 0.16f, 0.29f, 0.41f, 0.53f, 0.65f, 0.77f, 0.87f, 0.95f
    };

    // Strength multiplier relative to user's Gboard strength slider (never exceeds 1.45x)
    public static final float[] STRENGTH_MULTIPLIERS = new float[] {
        1.00f, 1.04f, 1.09f, 1.15f, 1.21f, 1.27f, 1.33f, 1.38f, 1.42f, 1.45f
    };

    // Echo counts per bucket
    public static final int[] ECHO_COUNTS = new int[] {
        0, 0, 0, 0, 1, 1, 1, 2, 2, 2
    };

    public static final int[] NON_AMPLITUDE_ECHO_COUNTS = new int[] {
        0, 0, 0, 0, 1, 1, 1, 1, 2, 2
    };

    // Inter-pulse gaps (ms): non-primitive >= 20 ms, non-amplitude >= 30 ms, monotonically shrinking
    public static final long[] WAVEFORM_GAP_MS = new long[] {
        0L, 0L, 0L, 0L, 38L, 32L, 26L, 23L, 21L, 20L
    };

    public static final long[] NON_AMPLITUDE_GAP_MS = new long[] {
        0L, 0L, 0L, 0L, 42L, 38L, 34L, 32L, 30L, 30L
    };

    public static final int[] PRIMITIVE_GAP_MS = new int[] {
        0, 0, 0, 0, 36, 30, 24, 20, 17, 14
    };

    // Attenuated echo amplitude ratios relative to base amplitude
    public static final float[] ECHO1_AMP_RATIOS = new float[] {
        0f, 0f, 0f, 0f, 0.45f, 0.55f, 0.65f, 0.65f, 0.75f, 0.85f
    };

    public static final float[] ECHO2_AMP_RATIOS = new float[] {
        0f, 0f, 0f, 0f, 0f, 0f, 0f, 0.45f, 0.55f, 0.65f
    };

    // Non-amplitude timing-only durations per bucket
    public static final long[] NON_AMPLITUDE_PRIMARY_DURATIONS_MS = new long[] {
        10L, 12L, 14L, 16L, 18L, 20L, 22L, 24L, 25L, 26L
    };

    // Estimated active ms for predefined tiers (budget accounting)
    public static final long PREDEFINED_TICK_MS = 14L;
    public static final long PREDEFINED_CLICK_MS = 20L;
    public static final long PREDEFINED_HEAVY_MS = 26L;

    // Primitive budget estimates & scale multipliers
    public static final long PRIMITIVE_CLICK_MS = 10L;
    public static final long PRIMITIVE_TICK_MS = 8L;
    public static final long PRIMITIVE_RUSH_MS = 28L;
    public static final float[] PRIMITIVE_ECHO1_RATIOS = new float[] {
        0f, 0f, 0f, 0f, 0.45f, 0.52f, 0.60f, 0.65f, 0.72f, 0.80f
    };
    public static final float[] PRIMITIVE_ECHO2_RATIOS = new float[] {
        0f, 0f, 0f, 0f, 0f, 0f, 0f, 0.45f, 0.52f, 0.60f
    };

    // Peak rush rising waveform (10 + 12 + 15 = 37 ms <= 45 ms, gaps = 20 ms >= 20 ms)
    public static final long[] RUSH_STEP_DURATIONS_MS = new long[] { 10L, 12L, 15L };
    public static final long RUSH_GAP_MS = 20L;
    public static final float[] RUSH_AMP_RATIOS = new float[] { 0.70f, 1.15f, 1.45f };

    private GboardFlowHapticsConstants() {}

    public static int bucketForEffectiveFlow(float effectiveFlow) {
        if (!Float.isFinite(effectiveFlow) || effectiveFlow <= 0f) {
            return 0;
        }
        float clamped = Math.min(1f, effectiveFlow);
        for (int i = BUCKET_COUNT - 1; i >= 1; i--) {
            if (clamped >= BUCKET_THRESHOLDS[i]) {
                return i;
            }
        }
        return 0;
    }
}
