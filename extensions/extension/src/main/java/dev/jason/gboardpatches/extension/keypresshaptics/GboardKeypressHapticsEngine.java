package dev.jason.gboardpatches.extension.keypresshaptics;

import android.content.Context;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.os.VibrationAttributes;
import android.os.VibrationEffect;
import android.os.Vibrator;
import android.util.Log;
import androidx.annotation.RequiresApi;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * Capability-routed keypress haptic engine for Android 14+ (API 34+).
 *
 * <p>Caches the resolved {@link Vibrator}, capability flags, {@link VibrationAttributes},
 * and pre-built {@link VibrationEffect} for the active {@code (backend, level)} pair so
 * hot-path key presses perform zero allocations and zero binder queries after warm-up.
 */
public final class GboardKeypressHapticsEngine {
    static final String LOG_TAG = "GboardKeypressHaptics";
    public static final int MIN_ENGINE_SDK = 34;
    static final int MIN_LEVEL = 0;
    static final int MAX_LEVEL = 100;
    static final int MIN_AMPLITUDE = 25;
    static final int MAX_AMPLITUDE = 255;
    static final long MIN_DURATION_MS = 8L;
    static final long MAX_DURATION_MS = 28L;
    static final float MIN_PRIMITIVE_SCALE = 0.15f;
    static final float MAX_PRIMITIVE_SCALE = 1.0f;
    static final int[] SAMPLE_LEVELS = new int[] { 10, 50, 100 };
    static final long SAMPLE_STEP_DELAY_MS = 180L;

    public static final class ResolvedEffect {
        public final GboardKeypressHapticsBackend resolvedBackend;
        public final int level;
        public final long durationMs;
        public final int amplitude;
        public final float primitiveScale;
        public final int predefinedEffectId;
        public final VibrationEffect vibrationEffect;

        ResolvedEffect(
                GboardKeypressHapticsBackend resolvedBackend,
                int level,
                long durationMs,
                int amplitude,
                float primitiveScale,
                int predefinedEffectId,
                VibrationEffect vibrationEffect) {
            this.resolvedBackend = resolvedBackend;
            this.level = level;
            this.durationMs = durationMs;
            this.amplitude = amplitude;
            this.primitiveScale = primitiveScale;
            this.predefinedEffectId = predefinedEffectId;
            this.vibrationEffect = vibrationEffect;
        }
    }

    public static final class FlowBucketEffect {
        public final int bucket;
        public final GboardKeypressHapticsBackend resolvedBackend;
        public final int primaryAmplitude;
        public final long gapMs;
        public final int echoCount;
        public final long activeDurationMs;
        public final boolean isPeakRush;
        public final int predefinedEffectId;
        public final VibrationEffect vibrationEffect;

        FlowBucketEffect(
                int bucket,
                GboardKeypressHapticsBackend resolvedBackend,
                int primaryAmplitude,
                long gapMs,
                int echoCount,
                long activeDurationMs,
                boolean isPeakRush,
                int predefinedEffectId,
                VibrationEffect vibrationEffect) {
            this.bucket = bucket;
            this.resolvedBackend = resolvedBackend;
            this.primaryAmplitude = primaryAmplitude;
            this.gapMs = gapMs;
            this.echoCount = echoCount;
            this.activeDurationMs = activeDurationMs;
            this.isPeakRush = isPeakRush;
            this.predefinedEffectId = predefinedEffectId;
            this.vibrationEffect = vibrationEffect;
        }
    }

    static final class FlowTable {
        final int baseLevel;
        final int flowIntensity;
        final GboardKeypressHapticsBackend configuredBackend;
        final FlowBucketEffect[] buckets;
        final FlowBucketEffect peakRush;

        FlowTable(
                int baseLevel,
                int flowIntensity,
                GboardKeypressHapticsBackend configuredBackend,
                FlowBucketEffect[] buckets,
                FlowBucketEffect peakRush) {
            this.baseLevel = baseLevel;
            this.flowIntensity = flowIntensity;
            this.configuredBackend = configuredBackend;
            this.buckets = buckets;
            this.peakRush = peakRush;
        }
    }

    interface VibratorPort {
        boolean hasVibrator();
        boolean hasAmplitudeControl();
        boolean supportsPrimitiveClick();
        default boolean supportsPrimitive(int primitiveId) {
            return primitiveId == 1 && supportsPrimitiveClick();
        }
        void vibrate(VibrationEffect effect, VibrationAttributes attributes);
    }

    private final VibratorPort vibrator;
    private final GboardKeypressHapticsSupport.Capabilities capabilities;
    private final int sdkInt;
    private final VibrationAttributes touchAttributes;
    private GboardKeypressHapticsBackend configuredBackend = GboardKeypressHapticsBackend.AUTO;
    private int cachedLevel = -1;
    private ResolvedEffect cachedEffect;
    private FlowTable cachedFlowTable;
    private long lastEnhancedDispatchMs = Long.MIN_VALUE;
    private long lastRushMs = Long.MIN_VALUE;
    private boolean rushArmed = true;
    private final long[] dutySlots = new long[GboardFlowHapticsConstants.DUTY_SLOTS];
    private long dutySlotHeadSecond = -1L;
    private final AtomicBoolean failureLogged = new AtomicBoolean(false);

    public static GboardKeypressHapticsEngine create(Context context) {
        Vibrator vibrator = GboardKeypressHapticsSupport.resolveDefaultVibrator(context);
        return create(vibrator, Build.VERSION.SDK_INT);
    }

    static GboardKeypressHapticsEngine create(Vibrator vibrator, int sdkInt) {
        if (vibrator == null) {
            return new GboardKeypressHapticsEngine(
                    null,
                    new GboardKeypressHapticsSupport.Capabilities(false, false, false),
                    sdkInt,
                    null);
        }
        return create(wrapVibrator(vibrator, sdkInt), sdkInt);
    }

    static GboardKeypressHapticsEngine create(VibratorPort port, int sdkInt) {
        GboardKeypressHapticsSupport.Capabilities capabilities = probePort(port, sdkInt);
        VibrationAttributes attributes = buildTouchAttributes(sdkInt);
        return new GboardKeypressHapticsEngine(port, capabilities, sdkInt, attributes);
    }

    private static GboardKeypressHapticsSupport.Capabilities probePort(
            VibratorPort port, int sdkInt) {
        if (port == null) {
            return new GboardKeypressHapticsSupport.Capabilities(false, false, false);
        }
        try {
            boolean hasVibrator = port.hasVibrator();
            if (!hasVibrator) {
                return new GboardKeypressHapticsSupport.Capabilities(false, false, false);
            }
            boolean hasAmplitude = port.hasAmplitudeControl();
            boolean api30 = sdkInt >= Build.VERSION_CODES.R
                    && Build.VERSION.SDK_INT >= Build.VERSION_CODES.R;
            boolean supportsClick = api30 && port.supportsPrimitiveClick();
            boolean supportsTick = api30 && port.supportsPrimitive(
                    VibrationEffect.Composition.PRIMITIVE_TICK);
            boolean supportsQuickRise = api30 && port.supportsPrimitive(
                    VibrationEffect.Composition.PRIMITIVE_QUICK_RISE);
            boolean supportsSpin = sdkInt >= Build.VERSION_CODES.S
                    && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S
                    && port.supportsPrimitive(VibrationEffect.Composition.PRIMITIVE_SPIN);
            return new GboardKeypressHapticsSupport.Capabilities(
                    true, hasAmplitude, supportsClick, supportsTick,
                    supportsQuickRise, supportsSpin);
        } catch (Throwable unavailable) {
            return new GboardKeypressHapticsSupport.Capabilities(false, false, false);
        }
    }

    private static VibratorPort wrapVibrator(Vibrator vibrator, int sdkInt) {
        return new VibratorPort() {
            @Override public boolean hasVibrator() {
                return vibrator.hasVibrator();
            }

            @Override public boolean hasAmplitudeControl() {
                return vibrator.hasAmplitudeControl();
            }

            @Override public boolean supportsPrimitiveClick() {
                return sdkInt >= Build.VERSION_CODES.R
                        && Build.VERSION.SDK_INT >= Build.VERSION_CODES.R
                        && vibrator.areAllPrimitivesSupported(
                                VibrationEffect.Composition.PRIMITIVE_CLICK);
            }

            @Override public boolean supportsPrimitive(int primitiveId) {
                return sdkInt >= Build.VERSION_CODES.R
                        && Build.VERSION.SDK_INT >= Build.VERSION_CODES.R
                        && vibrator.areAllPrimitivesSupported(primitiveId);
            }

            @Override public void vibrate(VibrationEffect effect, VibrationAttributes attributes) {
                if (sdkInt >= Build.VERSION_CODES.TIRAMISU
                        && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU
                        && attributes != null) {
                    vibrator.vibrate(effect, attributes);
                } else {
                    vibrator.vibrate(effect);
                }
            }
        };
    }

    private GboardKeypressHapticsEngine(
            VibratorPort vibrator,
            GboardKeypressHapticsSupport.Capabilities capabilities,
            int sdkInt,
            VibrationAttributes touchAttributes) {
        this.vibrator = vibrator;
        this.capabilities = capabilities;
        this.sdkInt = sdkInt;
        this.touchAttributes = touchAttributes;
    }

    private static VibrationAttributes buildTouchAttributes(int sdkInt) {
        if (sdkInt < Build.VERSION_CODES.TIRAMISU
                || Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) {
            return null;
        }
        try {
            return VibrationAttributes.createForUsage(VibrationAttributes.USAGE_TOUCH);
        } catch (Throwable unavailable) {
            return null;
        }
    }

    public static int clampLevel(int level) {
        if (level < MIN_LEVEL) return MIN_LEVEL;
        if (level > MAX_LEVEL) return MAX_LEVEL;
        return level;
    }

    public static GboardKeypressHapticsBackend resolveBackend(
            GboardKeypressHapticsBackend configured,
            GboardKeypressHapticsSupport.Capabilities capabilities,
            int sdkInt) {
        GboardKeypressHapticsBackend requested =
                configured == null ? GboardKeypressHapticsBackend.AUTO : configured;
        switch (requested) {
            case AUTO:
                return capabilities.hasAmplitudeControl
                        ? GboardKeypressHapticsBackend.ONESHOT
                        : GboardKeypressHapticsBackend.PREDEFINED;
            case ONESHOT:
                return GboardKeypressHapticsBackend.ONESHOT;
            case PRIMITIVE:
                if (sdkInt >= Build.VERSION_CODES.R && capabilities.supportsPrimitiveClick) {
                    return GboardKeypressHapticsBackend.PRIMITIVE;
                }
                return capabilities.hasAmplitudeControl
                        ? GboardKeypressHapticsBackend.ONESHOT
                        : GboardKeypressHapticsBackend.PREDEFINED;
            case PREDEFINED:
            default:
                return GboardKeypressHapticsBackend.PREDEFINED;
        }
    }

    public static ResolvedEffect buildEffect(
            GboardKeypressHapticsBackend configured,
            GboardKeypressHapticsSupport.Capabilities capabilities,
            int sdkInt,
            int rawLevel) {
        int level = clampLevel(rawLevel);
        GboardKeypressHapticsBackend resolved = resolveBackend(configured, capabilities, sdkInt);
        if (level == 0 || !capabilities.hasVibrator) {
            return new ResolvedEffect(resolved, level, 0L, 0, 0f, -1, null);
        }
        double fraction = (level - 1) / 99.0;
        switch (resolved) {
            case ONESHOT: {
                double ampCurve = 0.45 * fraction + 0.55 * Math.pow(fraction, 1.45);
                int amplitude = MIN_AMPLITUDE + (int) Math.round(
                        (MAX_AMPLITUDE - MIN_AMPLITUDE) * ampCurve);
                if (amplitude < MIN_AMPLITUDE) amplitude = MIN_AMPLITUDE;
                if (amplitude > MAX_AMPLITUDE) amplitude = MAX_AMPLITUDE;

                double durCurve = 0.5 * fraction + 0.5 * Math.pow(fraction, 1.3);
                long durationMs = MIN_DURATION_MS + Math.round(
                        (MAX_DURATION_MS - MIN_DURATION_MS) * durCurve);
                VibrationEffect effect = VibrationEffect.createOneShot(durationMs, amplitude);
                return new ResolvedEffect(
                        GboardKeypressHapticsBackend.ONESHOT,
                        level, durationMs, amplitude, 0f, -1, effect);
            }
            case PRIMITIVE: {
                float scaleCurve = (float) (0.4 * fraction + 0.6 * Math.pow(fraction, 1.35));
                float scale = MIN_PRIMITIVE_SCALE
                        + (MAX_PRIMITIVE_SCALE - MIN_PRIMITIVE_SCALE) * scaleCurve;
                if (scale < MIN_PRIMITIVE_SCALE) scale = MIN_PRIMITIVE_SCALE;
                if (scale > MAX_PRIMITIVE_SCALE) scale = MAX_PRIMITIVE_SCALE;
                VibrationEffect effect = (sdkInt >= Build.VERSION_CODES.R
                        && Build.VERSION.SDK_INT >= Build.VERSION_CODES.R)
                        ? VibrationEffect.startComposition()
                                .addPrimitive(VibrationEffect.Composition.PRIMITIVE_CLICK, scale)
                                .compose()
                        : null;
                return new ResolvedEffect(
                        GboardKeypressHapticsBackend.PRIMITIVE,
                        level, 0L, 0, scale, -1, effect);
            }
            case PREDEFINED:
            default: {
                if (sdkInt >= Build.VERSION_CODES.Q
                        && Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    int predefinedId = resolvePredefinedEffectId(level);
                    VibrationEffect effect = VibrationEffect.createPredefined(predefinedId);
                    return new ResolvedEffect(
                            GboardKeypressHapticsBackend.PREDEFINED,
                            level, 0L, 0, 0f, predefinedId, effect);
                }
                double ampCurve = 0.45 * fraction + 0.55 * Math.pow(fraction, 1.45);
                int amplitude = MIN_AMPLITUDE + (int) Math.round(
                        (MAX_AMPLITUDE - MIN_AMPLITUDE) * ampCurve);
                long durationMs = MIN_DURATION_MS + Math.round(
                        (MAX_DURATION_MS - MIN_DURATION_MS) * fraction);
                return new ResolvedEffect(
                        GboardKeypressHapticsBackend.ONESHOT,
                        level, durationMs, amplitude, 0f, -1,
                        VibrationEffect.createOneShot(durationMs, amplitude));
            }
        }
    }

    @RequiresApi(Build.VERSION_CODES.Q)
    static int resolvePredefinedEffectId(int clampedLevel) {
        if (clampedLevel <= 33) {
            return VibrationEffect.EFFECT_TICK;
        }
        if (clampedLevel <= 66) {
            return VibrationEffect.EFFECT_CLICK;
        }
        return VibrationEffect.EFFECT_HEAVY_CLICK;
    }

    public GboardKeypressHapticsSupport.Capabilities capabilities() {
        return capabilities;
    }

    public GboardKeypressHapticsBackend configuredBackend() {
        return configuredBackend;
    }

    public GboardKeypressHapticsBackend activeBackend() {
        return resolveBackend(configuredBackend, capabilities, sdkInt);
    }

    public ResolvedEffect cachedEffect() {
        return cachedEffect;
    }

    public void setBackend(GboardKeypressHapticsBackend backend) {
        GboardKeypressHapticsBackend next =
                backend == null ? GboardKeypressHapticsBackend.AUTO : backend;
        if (this.configuredBackend != next) {
            this.configuredBackend = next;
            this.cachedLevel = -1;
            this.cachedEffect = null;
            this.cachedFlowTable = null;
            logConfiguration(0, resolveBackend(next, capabilities, sdkInt), null);
        }
    }

    static FlowTable buildFlowTable(
            GboardKeypressHapticsBackend configured,
            GboardKeypressHapticsSupport.Capabilities capabilities,
            int sdkInt,
            int rawBaseLevel,
            int rawFlowIntensity) {
        int baseLevel = clampLevel(rawBaseLevel);
        int flowIntensity = Math.max(0, Math.min(100, rawFlowIntensity));
        GboardKeypressHapticsBackend resolved = resolveBackend(configured, capabilities, sdkInt);
        FlowBucketEffect[] buckets = new FlowBucketEffect[GboardFlowHapticsConstants.BUCKET_COUNT];
        if (baseLevel == 0 || !capabilities.hasVibrator) {
            for (int b = 0; b < GboardFlowHapticsConstants.BUCKET_COUNT; b++) {
                buckets[b] = new FlowBucketEffect(b, resolved, 0, 0L, 0, 0L, false, -1, null);
            }
            FlowBucketEffect rush = new FlowBucketEffect(
                    GboardFlowHapticsConstants.BUCKET_COUNT - 1,
                    resolved, 0, 0L, 0, 0L, true, -1, null);
            return new FlowTable(baseLevel, flowIntensity, configured, buckets, rush);
        }

        ResolvedEffect baseResolved = buildEffect(configured, capabilities, sdkInt, baseLevel);
        for (int b = 0; b < GboardFlowHapticsConstants.BUCKET_COUNT; b++) {
            buckets[b] = buildFlowBucket(b, resolved, capabilities, sdkInt, baseResolved);
        }
        FlowBucketEffect peakRush = buildPeakRushEffect(resolved, capabilities, sdkInt, baseResolved);
        return new FlowTable(baseLevel, flowIntensity, configured, buckets, peakRush);
    }

    private static FlowBucketEffect buildFlowBucket(
            int bucket,
            GboardKeypressHapticsBackend resolved,
            GboardKeypressHapticsSupport.Capabilities capabilities,
            int sdkInt,
            ResolvedEffect baseResolved) {
        float mult = Math.min(
                GboardFlowHapticsConstants.MAX_STRENGTH_MULTIPLIER,
                GboardFlowHapticsConstants.STRENGTH_MULTIPLIERS[bucket]);

        if (resolved == GboardKeypressHapticsBackend.PRIMITIVE
                && sdkInt >= Build.VERSION_CODES.R
                && Build.VERSION.SDK_INT >= Build.VERSION_CODES.R
                && capabilities.supportsPrimitiveClick) {
            float baseScale = baseResolved.primitiveScale > 0f
                    ? baseResolved.primitiveScale
                    : MIN_PRIMITIVE_SCALE;
            float primaryScale = Math.min(1f, baseScale * mult);
            int echoCount = GboardFlowHapticsConstants.ECHO_COUNTS[bucket];
            int gap = GboardFlowHapticsConstants.PRIMITIVE_GAP_MS[bucket];
            int echoPrim = capabilities.supportsPrimitiveTick
                    ? VibrationEffect.Composition.PRIMITIVE_TICK
                    : VibrationEffect.Composition.PRIMITIVE_CLICK;
            VibrationEffect.Composition comp = VibrationEffect.startComposition()
                    .addPrimitive(VibrationEffect.Composition.PRIMITIVE_CLICK, primaryScale);
            long activeMs = GboardFlowHapticsConstants.PRIMITIVE_CLICK_MS;
            if (echoCount >= 1) {
                float e1 = Math.min(1f, Math.max(0.05f,
                        baseScale * GboardFlowHapticsConstants.PRIMITIVE_ECHO1_RATIOS[bucket]));
                comp.addPrimitive(echoPrim, e1, gap);
                activeMs += GboardFlowHapticsConstants.PRIMITIVE_TICK_MS;
            }
            if (echoCount >= 2) {
                float e2 = Math.min(1f, Math.max(0.05f,
                        baseScale * GboardFlowHapticsConstants.PRIMITIVE_ECHO2_RATIOS[bucket]));
                comp.addPrimitive(echoPrim, e2, Math.max(10, gap - 2));
                activeMs += GboardFlowHapticsConstants.PRIMITIVE_TICK_MS;
            }
            activeMs = Math.min(GboardFlowHapticsConstants.MAX_ACTIVE_DURATION_MS, activeMs);
            return new FlowBucketEffect(
                    bucket, GboardKeypressHapticsBackend.PRIMITIVE,
                    Math.round(primaryScale * MAX_AMPLITUDE), gap, echoCount,
                    activeMs, false, -1, comp.compose());
        }

        if (resolved == GboardKeypressHapticsBackend.ONESHOT) {
            if (capabilities.hasAmplitudeControl) {
                int baseAmp = baseResolved.amplitude > 0 ? baseResolved.amplitude : MIN_AMPLITUDE;
                int primaryAmp = Math.min(MAX_AMPLITUDE, Math.round(baseAmp * mult));
                long primaryDur = baseResolved.durationMs > 0
                        ? baseResolved.durationMs
                        : MIN_DURATION_MS;
                int echoCount = GboardFlowHapticsConstants.ECHO_COUNTS[bucket];
                long gap = echoCount > 0
                        ? Math.max(GboardFlowHapticsConstants.MIN_NON_PRIMITIVE_GAP_MS,
                                GboardFlowHapticsConstants.WAVEFORM_GAP_MS[bucket])
                        : 0L;
                if (echoCount == 0) {
                    long activeMs = Math.min(GboardFlowHapticsConstants.MAX_ACTIVE_DURATION_MS, primaryDur);
                    return new FlowBucketEffect(
                            bucket, GboardKeypressHapticsBackend.ONESHOT,
                            primaryAmp, 0L, 0, activeMs, false, -1,
                            VibrationEffect.createOneShot(activeMs, primaryAmp));
                }
                int echo1Amp = Math.min(MAX_AMPLITUDE, Math.max(MIN_AMPLITUDE,
                        Math.round(baseAmp * GboardFlowHapticsConstants.ECHO1_AMP_RATIOS[bucket])));
                long e1Dur = GboardFlowHapticsConstants.ECHO1_DURATION_MS;
                if (echoCount == 1) {
                    long pDur = Math.min(primaryDur, GboardFlowHapticsConstants.MAX_ACTIVE_DURATION_MS - e1Dur);
                    long activeMs = pDur + e1Dur;
                    VibrationEffect effect = VibrationEffect.createWaveform(
                            new long[] { pDur, gap, e1Dur },
                            new int[] { primaryAmp, 0, echo1Amp },
                            -1);
                    return new FlowBucketEffect(
                            bucket, GboardKeypressHapticsBackend.ONESHOT,
                            primaryAmp, gap, 1, activeMs, false, -1, effect);
                }
                int echo2Amp = Math.min(MAX_AMPLITUDE, Math.max(MIN_AMPLITUDE,
                        Math.round(baseAmp * GboardFlowHapticsConstants.ECHO2_AMP_RATIOS[bucket])));
                long e2Dur = GboardFlowHapticsConstants.ECHO2_DURATION_MS;
                long pDur = Math.min(primaryDur,
                        GboardFlowHapticsConstants.MAX_ACTIVE_DURATION_MS - e1Dur - e2Dur);
                long gap2 = Math.max(GboardFlowHapticsConstants.MIN_NON_PRIMITIVE_GAP_MS, gap - 2L);
                long activeMs = pDur + e1Dur + e2Dur;
                VibrationEffect effect = VibrationEffect.createWaveform(
                        new long[] { pDur, gap, e1Dur, gap2, e2Dur },
                        new int[] { primaryAmp, 0, echo1Amp, 0, echo2Amp },
                        -1);
                return new FlowBucketEffect(
                        bucket, GboardKeypressHapticsBackend.ONESHOT,
                        primaryAmp, gap, 2, activeMs, false, -1, effect);
            }

            // Explicit ONESHOT on non-amplitude hardware: timing-only waveform, clamped >= 30 ms gaps
            long primaryDur = GboardFlowHapticsConstants.NON_AMPLITUDE_PRIMARY_DURATIONS_MS[bucket];
            int echoCount = GboardFlowHapticsConstants.NON_AMPLITUDE_ECHO_COUNTS[bucket];
            long gap = echoCount > 0
                    ? Math.max(GboardFlowHapticsConstants.MIN_NON_AMPLITUDE_GAP_MS,
                            GboardFlowHapticsConstants.NON_AMPLITUDE_GAP_MS[bucket])
                    : 0L;
            if (echoCount == 0) {
                return new FlowBucketEffect(
                        bucket, GboardKeypressHapticsBackend.ONESHOT,
                        0, 0L, 0, primaryDur, false, -1,
                        VibrationEffect.createOneShot(primaryDur, VibrationEffect.DEFAULT_AMPLITUDE));
            }
            long echoDur = GboardFlowHapticsConstants.NON_AMPLITUDE_ECHO_DURATION_MS;
            if (echoCount == 1) {
                long pDur = Math.min(primaryDur, GboardFlowHapticsConstants.MAX_ACTIVE_DURATION_MS - echoDur);
                VibrationEffect effect = VibrationEffect.createWaveform(
                        new long[] { 0L, pDur, gap, echoDur }, -1);
                return new FlowBucketEffect(
                        bucket, GboardKeypressHapticsBackend.ONESHOT,
                        0, gap, 1, pDur + echoDur, false, -1, effect);
            }
            long pDur = Math.min(primaryDur, GboardFlowHapticsConstants.MAX_ACTIVE_DURATION_MS - 2 * echoDur);
            VibrationEffect effect = VibrationEffect.createWaveform(
                    new long[] { 0L, pDur, gap, echoDur, gap, echoDur }, -1);
            return new FlowBucketEffect(
                    bucket, GboardKeypressHapticsBackend.ONESHOT,
                    0, gap, 2, pDur + 2 * echoDur, false, -1, effect);
        }

        // PREDEFINED (or AUTO on non-amplitude hardware)
        if (sdkInt >= Build.VERSION_CODES.Q && Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            int predefinedId = resolveFlowPredefinedId(bucket, baseResolved.predefinedEffectId);
            long activeMs = predefinedDurationEstimate(predefinedId);
            long gap = GboardFlowHapticsConstants.NON_AMPLITUDE_ECHO_COUNTS[bucket] > 0
                    ? Math.max(GboardFlowHapticsConstants.MIN_NON_AMPLITUDE_GAP_MS,
                            GboardFlowHapticsConstants.NON_AMPLITUDE_GAP_MS[bucket])
                    : 0L;
            return new FlowBucketEffect(
                    bucket, GboardKeypressHapticsBackend.PREDEFINED,
                    0, gap, 0, activeMs, false, predefinedId,
                    VibrationEffect.createPredefined(predefinedId));
        }
        return new FlowBucketEffect(
                bucket, GboardKeypressHapticsBackend.ONESHOT,
                baseResolved.amplitude, 0L, 0, baseResolved.durationMs, false, -1,
                baseResolved.vibrationEffect);
    }

    private static FlowBucketEffect buildPeakRushEffect(
            GboardKeypressHapticsBackend resolved,
            GboardKeypressHapticsSupport.Capabilities capabilities,
            int sdkInt,
            ResolvedEffect baseResolved) {
        if (resolved == GboardKeypressHapticsBackend.PRIMITIVE
                && sdkInt >= Build.VERSION_CODES.R
                && Build.VERSION.SDK_INT >= Build.VERSION_CODES.R
                && capabilities.supportsPrimitiveClick) {
            float baseScale = baseResolved.primitiveScale > 0f
                    ? baseResolved.primitiveScale
                    : MIN_PRIMITIVE_SCALE;
            float peakScale = Math.min(1f, baseScale * GboardFlowHapticsConstants.MAX_STRENGTH_MULTIPLIER);
            VibrationEffect.Composition comp = VibrationEffect.startComposition();
            if (capabilities.supportsPrimitiveQuickRise) {
                comp.addPrimitive(VibrationEffect.Composition.PRIMITIVE_QUICK_RISE, peakScale)
                        .addPrimitive(VibrationEffect.Composition.PRIMITIVE_CLICK, peakScale, 14);
            } else if (sdkInt >= Build.VERSION_CODES.S
                    && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S
                    && capabilities.supportsPrimitiveSpin) {
                comp.addPrimitive(VibrationEffect.Composition.PRIMITIVE_SPIN, peakScale)
                        .addPrimitive(VibrationEffect.Composition.PRIMITIVE_CLICK, peakScale, 14);
            } else {
                comp.addPrimitive(VibrationEffect.Composition.PRIMITIVE_CLICK, baseScale)
                        .addPrimitive(VibrationEffect.Composition.PRIMITIVE_CLICK, peakScale, 14);
            }
            return new FlowBucketEffect(
                    GboardFlowHapticsConstants.BUCKET_COUNT - 1,
                    GboardKeypressHapticsBackend.PRIMITIVE,
                    Math.round(peakScale * MAX_AMPLITUDE), 14L, 1,
                    GboardFlowHapticsConstants.PRIMITIVE_RUSH_MS, true, -1, comp.compose());
        }

        if (resolved == GboardKeypressHapticsBackend.ONESHOT && capabilities.hasAmplitudeControl) {
            int baseAmp = baseResolved.amplitude > 0 ? baseResolved.amplitude : MIN_AMPLITUDE;
            int a0 = Math.min(MAX_AMPLITUDE, Math.max(MIN_AMPLITUDE,
                    Math.round(baseAmp * GboardFlowHapticsConstants.RUSH_AMP_RATIOS[0])));
            int a1 = Math.min(MAX_AMPLITUDE, Math.max(MIN_AMPLITUDE,
                    Math.round(baseAmp * GboardFlowHapticsConstants.RUSH_AMP_RATIOS[1])));
            int a2 = Math.min(MAX_AMPLITUDE, Math.max(MIN_AMPLITUDE,
                    Math.round(baseAmp * GboardFlowHapticsConstants.RUSH_AMP_RATIOS[2])));
            long d0 = GboardFlowHapticsConstants.RUSH_STEP_DURATIONS_MS[0];
            long d1 = GboardFlowHapticsConstants.RUSH_STEP_DURATIONS_MS[1];
            long d2 = GboardFlowHapticsConstants.RUSH_STEP_DURATIONS_MS[2];
            long gap = Math.max(GboardFlowHapticsConstants.MIN_NON_PRIMITIVE_GAP_MS,
                    GboardFlowHapticsConstants.RUSH_GAP_MS);
            long activeMs = d0 + d1 + d2;
            VibrationEffect effect = VibrationEffect.createWaveform(
                    new long[] { d0, gap, d1, gap, d2 },
                    new int[] { a0, 0, a1, 0, a2 },
                    -1);
            return new FlowBucketEffect(
                    GboardFlowHapticsConstants.BUCKET_COUNT - 1,
                    GboardKeypressHapticsBackend.ONESHOT,
                    a2, gap, 2, activeMs, true, -1, effect);
        }

        if (sdkInt >= Build.VERSION_CODES.Q && Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            return new FlowBucketEffect(
                    GboardFlowHapticsConstants.BUCKET_COUNT - 1,
                    GboardKeypressHapticsBackend.PREDEFINED,
                    0, GboardFlowHapticsConstants.MIN_NON_AMPLITUDE_GAP_MS, 0,
                    GboardFlowHapticsConstants.PREDEFINED_HEAVY_MS, true,
                    VibrationEffect.EFFECT_HEAVY_CLICK,
                    VibrationEffect.createPredefined(VibrationEffect.EFFECT_HEAVY_CLICK));
        }

        return buildFlowBucket(
                GboardFlowHapticsConstants.BUCKET_COUNT - 1,
                resolved, capabilities, sdkInt, baseResolved);
    }

    @RequiresApi(Build.VERSION_CODES.Q)
    private static int resolveFlowPredefinedId(int bucket, int baseId) {
        if (bucket <= 2) {
            return baseId >= 0 ? baseId : VibrationEffect.EFFECT_TICK;
        }
        if (bucket <= 3) {
            return baseId == VibrationEffect.EFFECT_HEAVY_CLICK
                    ? VibrationEffect.EFFECT_HEAVY_CLICK
                    : VibrationEffect.EFFECT_CLICK;
        }
        if (bucket <= 6) {
            return baseId == VibrationEffect.EFFECT_TICK
                    ? VibrationEffect.EFFECT_CLICK
                    : VibrationEffect.EFFECT_HEAVY_CLICK;
        }
        return VibrationEffect.EFFECT_HEAVY_CLICK;
    }

    @RequiresApi(Build.VERSION_CODES.Q)
    private static long predefinedDurationEstimate(int effectId) {
        if (effectId == VibrationEffect.EFFECT_TICK) {
            return GboardFlowHapticsConstants.PREDEFINED_TICK_MS;
        }
        if (effectId == VibrationEffect.EFFECT_HEAVY_CLICK) {
            return GboardFlowHapticsConstants.PREDEFINED_HEAVY_MS;
        }
        return GboardFlowHapticsConstants.PREDEFINED_CLICK_MS;
    }

    FlowTable cachedFlowTable() {
        return cachedFlowTable;
    }

    public boolean vibrateWithFlow(
            int rawBaseLevel,
            float rawFlowLevel,
            int rawFlowIntensity,
            long nowMs) {
        if (sdkInt < MIN_ENGINE_SDK || vibrator == null || !capabilities.hasVibrator) {
            return false;
        }
        int baseLevel = clampLevel(rawBaseLevel);
        if (baseLevel == 0) {
            return true;
        }
        int flowIntensity = Math.max(0, Math.min(100, rawFlowIntensity));
        FlowTable table = ensureFlowTable(baseLevel, flowIntensity);

        if (!Float.isFinite(rawFlowLevel) || rawFlowLevel <= 0f || flowIntensity == 0) {
            rushArmed = true;
            FlowBucketEffect base = table.buckets[0];
            if (base.vibrationEffect == null) {
                return false;
            }
            recordDuty(nowMs, base.activeDurationMs);
            return dispatchEffect(base.vibrationEffect);
        }

        float effectiveFlow = Math.min(1f, Math.max(0f, rawFlowLevel) * (flowIntensity / 100f));
        int bucket = GboardFlowHapticsConstants.bucketForEffectiveFlow(effectiveFlow);
        if (bucket < GboardFlowHapticsConstants.PEAK_RUSH_REARM_BELOW_BUCKET) {
            rushArmed = true;
        }

        boolean rateLimited = lastEnhancedDispatchMs != Long.MIN_VALUE
                && nowMs >= lastEnhancedDispatchMs
                && (nowMs - lastEnhancedDispatchMs) < GboardFlowHapticsConstants.MIN_ENHANCED_INTERVAL_MS;

        FlowBucketEffect selected;
        if (rateLimited || bucket == 0) {
            selected = table.buckets[0];
        } else if (bucket >= GboardFlowHapticsConstants.PEAK_RUSH_MIN_BUCKET
                && rushArmed
                && (lastRushMs == Long.MIN_VALUE
                        || nowMs - lastRushMs >= GboardFlowHapticsConstants.PEAK_RUSH_COOLDOWN_MS)) {
            selected = table.peakRush;
        } else {
            selected = table.buckets[bucket];
        }

        if (selected != table.buckets[0]
                && currentDutyMs(nowMs) + selected.activeDurationMs > GboardFlowHapticsConstants.DUTY_BUDGET_MS) {
            selected = table.buckets[0];
        }

        if (selected != table.buckets[0]) {
            if (selected.isPeakRush) {
                rushArmed = false;
                lastRushMs = nowMs;
            }
            lastEnhancedDispatchMs = nowMs;
        }

        if (selected.vibrationEffect == null) {
            return false;
        }
        recordDuty(nowMs, selected.activeDurationMs);
        return dispatchEffect(selected.vibrationEffect);
    }

    private FlowTable ensureFlowTable(int baseLevel, int flowIntensity) {
        FlowTable table = cachedFlowTable;
        if (table == null
                || table.baseLevel != baseLevel
                || table.flowIntensity != flowIntensity
                || table.configuredBackend != configuredBackend) {
            table = buildFlowTable(configuredBackend, capabilities, sdkInt, baseLevel, flowIntensity);
            cachedFlowTable = table;
            logConfiguration(baseLevel, resolveBackend(configuredBackend, capabilities, sdkInt), null);
        }
        return table;
    }

    private void advanceDutyWindow(long nowMs) {
        long sec = Math.max(0L, nowMs) / GboardFlowHapticsConstants.DUTY_BUCKET_MS;
        if (dutySlotHeadSecond < 0L) {
            dutySlotHeadSecond = sec;
            return;
        }
        if (sec <= dutySlotHeadSecond) {
            return;
        }
        long diff = sec - dutySlotHeadSecond;
        if (diff >= GboardFlowHapticsConstants.DUTY_SLOTS) {
            for (int i = 0; i < GboardFlowHapticsConstants.DUTY_SLOTS; i++) {
                dutySlots[i] = 0L;
            }
        } else {
            for (long s = dutySlotHeadSecond + 1L; s <= sec; s++) {
                dutySlots[(int) (s % GboardFlowHapticsConstants.DUTY_SLOTS)] = 0L;
            }
        }
        dutySlotHeadSecond = sec;
    }

    private void recordDuty(long nowMs, long activeMs) {
        if (activeMs <= 0L) {
            return;
        }
        advanceDutyWindow(nowMs);
        dutySlots[(int) (dutySlotHeadSecond % GboardFlowHapticsConstants.DUTY_SLOTS)] += activeMs;
    }

    long currentDutyMs(long nowMs) {
        advanceDutyWindow(nowMs);
        long total = 0L;
        for (int i = 0; i < GboardFlowHapticsConstants.DUTY_SLOTS; i++) {
            total += dutySlots[i];
        }
        return total;
    }

    public void playFlowPreviewSequence(int baseLevel, int flowIntensity, Handler handler) {
        if (sdkInt < MIN_ENGINE_SDK || vibrator == null || !capabilities.hasVibrator) {
            return;
        }
        int clampedBase = clampLevel(baseLevel);
        if (clampedBase == 0) {
            return;
        }
        FlowTable table = ensureFlowTable(clampedBase, Math.max(0, Math.min(100, flowIntensity)));
        int[] previewBuckets = GboardFlowHapticsConstants.PREVIEW_BUCKETS;
        for (int i = 0; i < previewBuckets.length; i++) {
            final FlowBucketEffect bucketEffect = table.buckets[previewBuckets[i]];
            if (bucketEffect.vibrationEffect == null) {
                continue;
            }
            if (i == 0 || handler == null) {
                dispatchEffect(bucketEffect.vibrationEffect);
            } else {
                handler.postDelayed(
                        () -> dispatchEffect(bucketEffect.vibrationEffect),
                        i * GboardFlowHapticsConstants.PREVIEW_STEP_DELAY_MS);
            }
        }
    }

    public static void playFlowPreviewSequence(Context context, int flowIntensity) {
        if (context == null || Build.VERSION.SDK_INT < MIN_ENGINE_SDK) {
            return;
        }
        GboardKeypressHapticsEngine engine = create(context);
        engine.setBackend(
                dev.jason.gboardpatches.extension.settings.GboardPatchesSettings
                        .readKeypressHapticsBackend(context));
        engine.playFlowPreviewSequence(
                GboardFlowHapticsConstants.PREVIEW_BASE_LEVEL,
                flowIntensity,
                new Handler(Looper.getMainLooper()));
    }

    public boolean vibrate(int rawLevel) {
        if (sdkInt < MIN_ENGINE_SDK || vibrator == null || !capabilities.hasVibrator) {
            return false;
        }
        int level = clampLevel(rawLevel);
        if (level == 0) {
            if (cachedLevel != 0) {
                cachedLevel = 0;
                cachedEffect = null;
            }
            return true;
        }
        ResolvedEffect effect = cachedEffect;
        if (effect == null || cachedLevel != level) {
            effect = buildEffect(configuredBackend, capabilities, sdkInt, level);
            cachedEffect = effect;
            cachedLevel = level;
            logConfiguration(level, effect.resolvedBackend, effect);
        }
        if (effect.vibrationEffect == null) {
            return false;
        }
        return dispatchEffect(effect.vibrationEffect);
    }

    public void playSampleSequence(Handler handler) {
        if (sdkInt < MIN_ENGINE_SDK || vibrator == null || !capabilities.hasVibrator) {
            return;
        }
        for (int i = 0; i < SAMPLE_LEVELS.length; i++) {
            final int sampleLevel = SAMPLE_LEVELS[i];
            if (i == 0 || handler == null) {
                vibrate(sampleLevel);
            } else {
                handler.postDelayed(() -> vibrate(sampleLevel), i * SAMPLE_STEP_DELAY_MS);
            }
        }
    }

    public static void playSampleSequence(Context context, GboardKeypressHapticsBackend backend) {
        if (context == null || Build.VERSION.SDK_INT < MIN_ENGINE_SDK) {
            return;
        }
        GboardKeypressHapticsEngine engine = create(context);
        engine.setBackend(backend);
        Handler handler = new Handler(Looper.getMainLooper());
        engine.playSampleSequence(handler);
    }

    private boolean dispatchEffect(VibrationEffect effect) {
        try {
            vibrator.vibrate(effect, touchAttributes);
            return true;
        } catch (Throwable error) {
            logFailureOnce("dispatchEffect", error);
            return false;
        }
    }

    private void logFailureOnce(String stage, Throwable error) {
        if (failureLogged.compareAndSet(false, true)) {
            try {
                Log.w(LOG_TAG, "Keypress haptics failure in " + stage, error);
            } catch (Throwable ignored) {
                // Logging must never interfere with keypress haptics.
            }
        }
    }

    private void logConfiguration(
            int level,
            GboardKeypressHapticsBackend resolvedBackend,
            ResolvedEffect effect) {
        try {
            String params;
            if (effect == null) {
                params = "pending";
            } else if (resolvedBackend == GboardKeypressHapticsBackend.ONESHOT) {
                params = "durationMs=" + effect.durationMs + ",amplitude=" + effect.amplitude;
            } else if (resolvedBackend == GboardKeypressHapticsBackend.PRIMITIVE) {
                params = "scale=" + effect.primitiveScale;
            } else {
                params = "effectId=" + effect.predefinedEffectId;
            }
            Log.d(LOG_TAG, "sdk=" + sdkInt
                    + " hasVibrator=" + capabilities.hasVibrator
                    + " amplitudeControl=" + capabilities.hasAmplitudeControl
                    + " primitiveClick=" + capabilities.supportsPrimitiveClick
                    + " configured=" + configuredBackend.storageValue()
                    + " backend=" + resolvedBackend.storageValue()
                    + " level=" + level
                    + " " + params);
        } catch (Throwable ignored) {
            // Logging must never interfere with keypress haptics.
        }
    }
}
