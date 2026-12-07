package dev.jason.gboardpatches.extension.keypresshaptics;

import android.content.Context;
import android.content.SharedPreferences;
import android.os.Build;
import dev.jason.gboardpatches.extension.flagsettings.GboardFlagRuntimeContext;
import dev.jason.gboardpatches.extension.settings.GboardPatchesSettings;

/** Selected-only flag and keypress-haptics runtime callbacks. Fail-safe on every error. */
@SuppressWarnings("unused")
public final class GboardKeypressHapticsRuntime {
    private static final class ConfigSnapshot {
        final boolean enabled;
        final GboardKeypressHapticsBackend backend;

        ConfigSnapshot(boolean enabled, GboardKeypressHapticsBackend backend) {
            this.enabled = enabled;
            this.backend = backend;
        }
    }

    private static final Object LOCK = new Object();
    private static volatile ConfigSnapshot cachedSnapshot;
    private static volatile GboardKeypressHapticsEngine cachedEngine;
    private static volatile SharedPreferences observedPreferences;
    private static final SharedPreferences.OnSharedPreferenceChangeListener PREF_LISTENER =
            (preferences, key) -> {
                if (key == null
                        || GboardKeypressHapticsSettings.PREF_KEY_ENABLED.equals(key)
                        || GboardKeypressHapticsSettings.PREF_KEY_BACKEND.equals(key)) {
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
            return false;
        }
    }

    public static boolean playKeypressHaptic(Context context, int strengthLevel) {
        return playKeypressHaptic(context, strengthLevel, Build.VERSION.SDK_INT);
    }

    static boolean playKeypressHaptic(Context context, int strengthLevel, int sdkInt) {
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
            return engine.vibrate(strengthLevel);
        } catch (Throwable unavailable) {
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
        } catch (Throwable ignored) {
            // Keep existing cached snapshot on error.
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
                    GboardKeypressHapticsSettings.DEFAULT_BACKEND);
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
        ConfigSnapshot next = new ConfigSnapshot(enabled, backend);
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
