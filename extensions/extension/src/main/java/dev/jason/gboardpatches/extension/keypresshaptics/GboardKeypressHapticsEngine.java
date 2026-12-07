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

/**
 * Capability-routed keypress haptic engine for Android 14+ (API 34+).
 *
 * <p>Caches the resolved {@link Vibrator}, capability flags, {@link VibrationAttributes},
 * and pre-built {@link VibrationEffect} for the active {@code (backend, level)} pair so
 * hot-path key presses perform zero allocations and zero binder queries after warm-up.
 */
public final class GboardKeypressHapticsEngine {
    static final String LOG_TAG = "GboardKeypressHaptics";
    static final int MIN_ENGINE_SDK = 34;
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

    interface VibratorPort {
        boolean hasVibrator();
        boolean hasAmplitudeControl();
        boolean supportsPrimitiveClick();
        void vibrate(VibrationEffect effect, VibrationAttributes attributes);
    }

    private final VibratorPort vibrator;
    private final GboardKeypressHapticsSupport.Capabilities capabilities;
    private final int sdkInt;
    private final VibrationAttributes touchAttributes;
    private GboardKeypressHapticsBackend configuredBackend = GboardKeypressHapticsBackend.AUTO;
    private int cachedLevel = -1;
    private ResolvedEffect cachedEffect;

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
            boolean supportsPrimitive = sdkInt >= Build.VERSION_CODES.R
                    && port.supportsPrimitiveClick();
            return new GboardKeypressHapticsSupport.Capabilities(
                    true, hasAmplitude, supportsPrimitive);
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
            logConfiguration(0, resolveBackend(next, capabilities, sdkInt), null);
        }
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
        } catch (Throwable ignored) {
            return false;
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
