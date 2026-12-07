package dev.jason.gboardpatches.extension.keypresshaptics;

import android.content.Context;
import android.os.Build;
import android.os.VibrationEffect;
import android.os.Vibrator;
import android.os.VibratorManager;

/** Read-only device capability probe for keypress haptics. */
public final class GboardKeypressHapticsSupport {
    private GboardKeypressHapticsSupport() {}

    public static final class Capabilities {
        public final boolean hasVibrator;
        public final boolean hasAmplitudeControl;
        public final boolean supportsPrimitiveClick;
        public final boolean supportsPrimitiveTick;
        public final boolean supportsPrimitiveQuickRise;
        public final boolean supportsPrimitiveSpin;

        public Capabilities(boolean hasVibrator, boolean hasAmplitudeControl,
                boolean supportsPrimitiveClick) {
            this(hasVibrator, hasAmplitudeControl, supportsPrimitiveClick,
                    false, false, false);
        }

        public Capabilities(boolean hasVibrator, boolean hasAmplitudeControl,
                boolean supportsPrimitiveClick, boolean supportsPrimitiveTick,
                boolean supportsPrimitiveQuickRise, boolean supportsPrimitiveSpin) {
            this.hasVibrator = hasVibrator;
            this.hasAmplitudeControl = hasAmplitudeControl;
            this.supportsPrimitiveClick = supportsPrimitiveClick;
            this.supportsPrimitiveTick = supportsPrimitiveTick;
            this.supportsPrimitiveQuickRise = supportsPrimitiveQuickRise;
            this.supportsPrimitiveSpin = supportsPrimitiveSpin;
        }
    }

    public static Vibrator resolveDefaultVibrator(Context context) {
        if (context == null) return null;
        try {
            return resolveDefaultVibratorOrThrow(context);
        } catch (Throwable unavailable) {
            return null;
        }
    }

    private static Vibrator resolveDefaultVibratorOrThrow(Context context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            VibratorManager manager = context.getSystemService(VibratorManager.class);
            if (manager != null) {
                Vibrator defaultVibrator = manager.getDefaultVibrator();
                if (defaultVibrator != null) {
                    return defaultVibrator;
                }
            }
        }
        return context.getSystemService(Vibrator.class);
    }

    public static Capabilities probe(Context context) {
        return probe(resolveDefaultVibrator(context), Build.VERSION.SDK_INT);
    }

    public static Capabilities probe(Vibrator vibrator) {
        return probe(vibrator, Build.VERSION.SDK_INT);
    }

    static Capabilities probe(Vibrator vibrator, int sdkInt) {
        if (vibrator == null) {
            return new Capabilities(false, false, false);
        }
        try {
            boolean hasVibrator = vibrator.hasVibrator();
            if (!hasVibrator) {
                return new Capabilities(false, false, false);
            }
            boolean hasAmplitudeControl = vibrator.hasAmplitudeControl();
            boolean api30 = sdkInt >= Build.VERSION_CODES.R
                    && Build.VERSION.SDK_INT >= Build.VERSION_CODES.R;
            boolean supportsPrimitiveClick = api30 && vibrator.areAllPrimitivesSupported(
                    VibrationEffect.Composition.PRIMITIVE_CLICK);
            boolean supportsPrimitiveTick = api30 && vibrator.areAllPrimitivesSupported(
                    VibrationEffect.Composition.PRIMITIVE_TICK);
            boolean supportsPrimitiveQuickRise = api30 && vibrator.areAllPrimitivesSupported(
                    VibrationEffect.Composition.PRIMITIVE_QUICK_RISE);
            boolean supportsPrimitiveSpin = sdkInt >= Build.VERSION_CODES.S
                    && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S
                    && vibrator.areAllPrimitivesSupported(
                            VibrationEffect.Composition.PRIMITIVE_SPIN);
            return new Capabilities(true, hasAmplitudeControl, supportsPrimitiveClick,
                    supportsPrimitiveTick, supportsPrimitiveQuickRise, supportsPrimitiveSpin);
        } catch (Throwable unavailable) {
            return new Capabilities(false, false, false);
        }
    }

    public static Boolean read(Context context) {
        if (context == null) return null;
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) return Boolean.FALSE;
        try {
            Vibrator vibrator = resolveDefaultVibratorOrThrow(context);
            return vibrator != null && vibrator.hasVibrator()
                    && vibrator.areAllPrimitivesSupported(
                            VibrationEffect.Composition.PRIMITIVE_CLICK);
        } catch (Throwable unavailable) {
            return null;
        }
    }
}
