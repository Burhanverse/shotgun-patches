package dev.jason.gboardpatches.extension.flowmode;

import android.content.Context;
import android.content.SharedPreferences;

import dev.jason.gboardpatches.extension.flagsettings.GboardBooleanFlagSettings;
import dev.jason.gboardpatches.extension.settings.GboardPatchesSettings;

public final class GboardFlowModeSettings {
    public static final String PREF_KEY_ENABLED = "pref_flow_mode_animation_enabled";
    public static final boolean DEFAULT_ENABLED = true;
    public static final String PREF_KEY_HAPTICS_ENABLED = "pref_flow_mode_haptics_enabled";
    public static final boolean DEFAULT_HAPTICS_ENABLED = false;
    public static final String PREF_KEY_HAPTICS_INTENSITY = "pref_flow_mode_haptics_intensity";
    public static final int MIN_HAPTICS_INTENSITY = 0;
    public static final int MAX_HAPTICS_INTENSITY = 100;
    public static final int STEP_HAPTICS_INTENSITY = 5;
    public static final int DEFAULT_HAPTICS_INTENSITY = 60;

    private GboardFlowModeSettings() {
    }

    public static boolean readEnabled(Context context) {
        if (context == null || !GboardPatchesSettings.isUserUnlocked(context)) {
            return false;
        }
        SharedPreferences preferences = GboardPatchesSettings.preferencesOrNull(context);
        return preferences != null && readEnabled(preferences);
    }

    public static boolean readEnabled(SharedPreferences preferences) {
        try {
            return GboardBooleanFlagSettings.readEnabled(
                    preferences,
                    PREF_KEY_ENABLED,
                    DEFAULT_ENABLED);
        } catch (Throwable ignored) {
            return false;
        }
    }

    public static void ensureDefault(SharedPreferences preferences) {
        try {
            GboardBooleanFlagSettings.ensureDefault(
                    preferences,
                    PREF_KEY_ENABLED,
                    DEFAULT_ENABLED);
        } catch (Throwable ignored) {
        }
    }

    public static boolean writeEnabled(SharedPreferences preferences, boolean enabled) {
        try {
            return GboardBooleanFlagSettings.writeEnabled(
                    preferences,
                    PREF_KEY_ENABLED,
                    enabled);
        } catch (Throwable ignored) {
            return false;
        }
    }

    public static boolean writeEnabled(Context context, SharedPreferences preferences, boolean enabled) {
        boolean written = writeEnabled(preferences, enabled);
        if (written && context != null) {
            GboardFlowModeRuntime.onSettingsChanged(context);
            dev.jason.gboardpatches.extension.keypresshaptics.GboardKeypressHapticsRuntime
                    .onSettingsChanged(context);
        }
        return written;
    }

    public static boolean readHapticsEnabled(Context context) {
        if (context == null || !GboardPatchesSettings.isUserUnlocked(context)) {
            return false;
        }
        SharedPreferences preferences = GboardPatchesSettings.preferencesOrNull(context);
        return preferences != null && readHapticsEnabled(preferences);
    }

    public static boolean readHapticsEnabled(SharedPreferences preferences) {
        if (preferences == null) {
            return DEFAULT_HAPTICS_ENABLED;
        }
        try {
            Object value = preferences.getAll().get(PREF_KEY_HAPTICS_ENABLED);
            return Boolean.TRUE.equals(value)
                    || (value instanceof String text && "true".equalsIgnoreCase(text));
        } catch (Throwable ignored) {
            return DEFAULT_HAPTICS_ENABLED;
        }
    }

    public static boolean writeHapticsEnabled(SharedPreferences preferences, boolean enabled) {
        if (preferences == null) {
            return false;
        }
        try {
            return preferences.edit().putBoolean(PREF_KEY_HAPTICS_ENABLED, enabled).commit();
        } catch (Throwable ignored) {
            return false;
        }
    }

    public static boolean writeHapticsEnabled(Context context, boolean enabled) {
        if (context == null) {
            return false;
        }
        SharedPreferences preferences = GboardPatchesSettings.preferencesOrNull(context);
        boolean written = writeHapticsEnabled(preferences, enabled);
        if (written) {
            dev.jason.gboardpatches.extension.keypresshaptics.GboardKeypressHapticsRuntime
                    .onSettingsChanged(context);
        }
        return written;
    }

    public static int clampAndSnapIntensity(int value) {
        int clamped = Math.max(MIN_HAPTICS_INTENSITY, Math.min(MAX_HAPTICS_INTENSITY, value));
        return Math.round(clamped / (float) STEP_HAPTICS_INTENSITY) * STEP_HAPTICS_INTENSITY;
    }

    public static int readHapticsIntensity(Context context) {
        if (context == null || !GboardPatchesSettings.isUserUnlocked(context)) {
            return DEFAULT_HAPTICS_INTENSITY;
        }
        SharedPreferences preferences = GboardPatchesSettings.preferencesOrNull(context);
        return readHapticsIntensity(preferences);
    }

    public static int readHapticsIntensity(SharedPreferences preferences) {
        if (preferences == null) {
            return DEFAULT_HAPTICS_INTENSITY;
        }
        try {
            Object value = preferences.getAll().get(PREF_KEY_HAPTICS_INTENSITY);
            if (value instanceof Number num) {
                return clampAndSnapIntensity(num.intValue());
            }
            if (value instanceof String text) {
                return clampAndSnapIntensity(Integer.parseInt(text.trim()));
            }
            return DEFAULT_HAPTICS_INTENSITY;
        } catch (Throwable ignored) {
            return DEFAULT_HAPTICS_INTENSITY;
        }
    }

    public static boolean writeHapticsIntensity(SharedPreferences preferences, int intensity) {
        if (preferences == null) {
            return false;
        }
        try {
            return preferences.edit()
                    .putInt(PREF_KEY_HAPTICS_INTENSITY, clampAndSnapIntensity(intensity))
                    .commit();
        } catch (Throwable ignored) {
            return false;
        }
    }

    public static boolean writeHapticsIntensity(Context context, int intensity) {
        if (context == null) {
            return false;
        }
        SharedPreferences preferences = GboardPatchesSettings.preferencesOrNull(context);
        boolean written = writeHapticsIntensity(preferences, intensity);
        if (written) {
            dev.jason.gboardpatches.extension.keypresshaptics.GboardKeypressHapticsRuntime
                    .onSettingsChanged(context);
        }
        return written;
    }
}
