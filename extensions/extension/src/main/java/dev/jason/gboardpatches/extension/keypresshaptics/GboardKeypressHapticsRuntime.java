package dev.jason.gboardpatches.extension.keypresshaptics;

import android.content.Context;
import android.content.SharedPreferences;
import android.os.Build;
import android.os.SystemClock;
import android.util.Log;
import dev.jason.gboardpatches.extension.flagsettings.GboardFlagRuntimeContext;
import dev.jason.gboardpatches.extension.flowmode.GboardFlowHapticsState;
import dev.jason.gboardpatches.extension.flowmode.GboardFlowModeSettings;
import dev.jason.gboardpatches.extension.settings.GboardPatchesSettings;
import java.util.concurrent.atomic.AtomicBoolean;

/** Selected-only flag and keypress-haptics runtime callbacks. Fail-safe on every error. */
@SuppressWarnings("unused")
public final class GboardKeypressHapticsRuntime {
    private static final class ConfigSnapshot {
        final boolean enabled;
        final GboardKeypressHapticsBackend backend;
        final boolean flowAnimationEnabled;
        final boolean flowHapticsEnabled;
        final int flowHapticsIntensity;

        ConfigSnapshot(
                boolean enabled,
                GboardKeypressHapticsBackend backend,
                boolean flowAnimationEnabled,
                boolean flowHapticsEnabled,
                int flowHapticsIntensity) {
            this.enabled = enabled;
            this.backend = backend;
            this.flowAnimationEnabled = flowAnimationEnabled;
            this.flowHapticsEnabled = flowHapticsEnabled;
            this.flowHapticsIntensity = flowHapticsIntensity;
        }
    }

    private static final Object LOCK = new Object();
    private static final AtomicBoolean FAILURE_LOGGED = new AtomicBoolean(false);
    private static volatile ConfigSnapshot cachedSnapshot;
    private static volatile GboardKeypressHapticsEngine cachedEngine;
    private static volatile SharedPreferences observedPreferences;
    private static final SharedPreferences.OnSharedPreferenceChangeListener PREF_LISTENER =
            (preferences, key) -> {
                if (key == null
                        || GboardKeypressHapticsSettings.PREF_KEY_ENABLED.equals(key)
                        || GboardKeypressHapticsSettings.PREF_KEY_BACKEND.equals(key)
                        || GboardFlowModeSettings.PREF_KEY_ENABLED.equals(key)
                        || GboardFlowModeSettings.PREF_KEY_HAPTICS_ENABLED.equals(key)
                        || GboardFlowModeSettings.PREF_KEY_HAPTICS_INTENSITY.equals(key)) {
                    refreshFromPreferences(preferences);
                }
            };

    private GboardKeypressHapticsRuntime() {}

    public static Object applyFlagValue(String name, Object original) {
        if (!GboardKeypressHapticsPolicy.isTarget(name, original)) return original;
        try {
            return applyFlagValue(name, original, GboardFlagRuntimeContext.resolveContext());
        } catch (Throwable unavailable) {
            return original;
        }
    }

    static Object applyFlagValue(String name, Object original, Context context) {
        if (!GboardKeypressHapticsPolicy.isTarget(name, original)) return original;
        try {
            Boolean enabled = GboardPatchesSettings.readRuntimeSetting(context,
                    GboardKeypressHapticsSettings::readEnabled, (Boolean) null);
            return GboardKeypressHapticsPolicy.maybeOverride(name, original, enabled);
        } catch (Throwable unavailable) {
            return original;
        }
    }

    public static boolean shouldOverrideSystemKeyboardVibration(Context context) {
        return shouldOverrideSystemKeyboardVibration(context, Build.VERSION.SDK_INT);
    }

    static boolean shouldOverrideSystemKeyboardVibration(Context context, int sdkInt) {
        if (sdkInt < GboardKeypressHapticsEngine.MIN_ENGINE_SDK) {
            return false;
        }
        try {
            return resolveSnapshot(context).enabled;
        } catch (Throwable unavailable) {
            logFailureOnce("shouldOverrideSystemKeyboardVibration", unavailable);
            return false;
        }
    }

    public static boolean playKeypressHaptic(Context context, int strengthLevel) {
        return playKeypressHaptic(context, strengthLevel, Build.VERSION.SDK_INT);
    }

    static boolean playKeypressHaptic(Context context, int strengthLevel, int sdkInt) {
        return playKeypressHaptic(context, strengthLevel, sdkInt, SystemClock.elapsedRealtime());
    }

    static boolean playKeypressHaptic(Context context, int strengthLevel, int sdkInt, long nowMs) {
        if (sdkInt < GboardKeypressHapticsEngine.MIN_ENGINE_SDK) {
            return false;
        }
        try {
            ConfigSnapshot snapshot = resolveSnapshot(context);
            if (!snapshot.enabled) {
                return false;
            }
            GboardKeypressHapticsEngine engine = resolveEngine(context, sdkInt);
            if (engine == null) {
                return false;
            }
            engine.setBackend(snapshot.backend);
            if (snapshot.flowHapticsEnabled && snapshot.flowAnimationEnabled) {
                try {
                    float flowLevel = GboardFlowHapticsState.readDecayedLevel(nowMs);
                    if (flowLevel > 0f) {
                        return engine.vibrateWithFlow(
                                strengthLevel, flowLevel, snapshot.flowHapticsIntensity, nowMs);
                    }
                } catch (Throwable error) {
                    logFailureOnce("playKeypressHaptic.flow", error);
                }
            }
            return engine.vibrate(strengthLevel);
        } catch (Throwable unavailable) {
            logFailureOnce("playKeypressHaptic", unavailable);
            return false;
        }
    }

    public static String formatStrengthLabel(Context context, int value) {
        return formatStrengthLabel(context, value, Build.VERSION.SDK_INT);
    }

    static String formatStrengthLabel(Context context, int value, int sdkInt) {
        if (sdkInt < GboardKeypressHapticsEngine.MIN_ENGINE_SDK) {
            return null;
        }
        try {
            if (!resolveSnapshot(context).enabled) {
                return null;
            }
            return GboardKeypressHapticsEngine.clampLevel(value) + "%";
        } catch (Throwable unavailable) {
            logFailureOnce("formatStrengthLabel", unavailable);
            return null;
        }
    }

    public static void onSettingsChanged(Context context) {
        if (context == null) {
            return;
        }
        try {
            SharedPreferences preferences = GboardPatchesSettings.preferencesOrNull(context);
            if (preferences != null) {
                ensureListener(preferences);
                refreshFromPreferences(preferences);
            }
        } catch (Throwable error) {
            logFailureOnce("onSettingsChanged", error);
        }
    }

    private static void logFailureOnce(String stage, Throwable error) {
        if (FAILURE_LOGGED.compareAndSet(false, true)) {
            try {
                Log.w(GboardKeypressHapticsEngine.LOG_TAG, "Runtime failure in " + stage, error);
            } catch (Throwable ignored) {
                // Logging must never interfere with keypress haptics.
            }
        }
    }

    static void resetForTest() {
        synchronized (LOCK) {
            if (observedPreferences != null) {
                try {
                    observedPreferences.unregisterOnSharedPreferenceChangeListener(PREF_LISTENER);
                } catch (Throwable ignored) {
                    // Ignore test teardown errors.
                }
            }
            observedPreferences = null;
            cachedSnapshot = null;
            cachedEngine = null;
            FAILURE_LOGGED.set(false);
        }
    }

    private static ConfigSnapshot resolveSnapshot(Context context) {
        ConfigSnapshot snapshot = cachedSnapshot;
        if (snapshot != null) {
            return snapshot;
        }
        Context resolved = context != null ? context : GboardFlagRuntimeContext.resolveContext();
        SharedPreferences preferences = GboardPatchesSettings.preferencesOrNull(resolved);
        if (preferences == null) {
            return new ConfigSnapshot(
                    GboardKeypressHapticsSettings.DEFAULT_ENABLED,
                    GboardKeypressHapticsSettings.DEFAULT_BACKEND,
                    GboardFlowModeSettings.DEFAULT_ENABLED,
                    GboardFlowModeSettings.DEFAULT_HAPTICS_ENABLED,
                    GboardFlowModeSettings.DEFAULT_HAPTICS_INTENSITY);
        }
        ensureListener(preferences);
        return refreshFromPreferences(preferences);
    }

    private static void ensureListener(SharedPreferences preferences) {
        if (observedPreferences == preferences) {
            return;
        }
        synchronized (LOCK) {
            if (observedPreferences != preferences) {
                if (observedPreferences != null) {
                    try {
                        observedPreferences.unregisterOnSharedPreferenceChangeListener(PREF_LISTENER);
                    } catch (Throwable ignored) {
                        // Ignore listener cleanup errors.
                    }
                }
                observedPreferences = preferences;
                preferences.registerOnSharedPreferenceChangeListener(PREF_LISTENER);
            }
        }
    }

    private static ConfigSnapshot refreshFromPreferences(SharedPreferences preferences) {
        boolean enabled = GboardKeypressHapticsSettings.readEnabled(preferences);
        GboardKeypressHapticsBackend backend = GboardKeypressHapticsSettings.readBackend(preferences);
        boolean flowAnim = GboardFlowModeSettings.readEnabled(preferences);
        boolean flowHaptics = GboardFlowModeSettings.readHapticsEnabled(preferences);
        int flowIntensity = GboardFlowModeSettings.readHapticsIntensity(preferences);
        ConfigSnapshot next = new ConfigSnapshot(
                enabled, backend, flowAnim, flowHaptics, flowIntensity);
        cachedSnapshot = next;
        GboardKeypressHapticsEngine engine = cachedEngine;
        if (engine != null) {
            engine.setBackend(backend);
        }
        return next;
    }

    private static GboardKeypressHapticsEngine resolveEngine(Context context, int sdkInt) {
        GboardKeypressHapticsEngine engine = cachedEngine;
        if (engine != null) {
            return engine;
        }
        Context resolved = context != null ? context : GboardFlagRuntimeContext.resolveContext();
        if (resolved == null) {
            return null;
        }
        synchronized (LOCK) {
            if (cachedEngine == null) {
                cachedEngine = sdkInt == Build.VERSION.SDK_INT
                        ? GboardKeypressHapticsEngine.create(resolved)
                        : GboardKeypressHapticsEngine.create(
                                GboardKeypressHapticsSupport.resolveDefaultVibrator(resolved),
                                sdkInt);
            }
            return cachedEngine;
        }
    }
}
