package dev.jason.gboardpatches.extension.keypresshaptics;

import java.util.Locale;

/**
 * User-selectable vibration backend for the Android 14+ keypress haptics engine.
 */
public enum GboardKeypressHapticsBackend {
    AUTO("auto"),
    ONESHOT("oneshot"),
    PRIMITIVE("primitive"),
    PREDEFINED("predefined");

    private final String storageValue;

    GboardKeypressHapticsBackend(String storageValue) {
        this.storageValue = storageValue;
    }

    public String storageValue() {
        return storageValue;
    }

    public static GboardKeypressHapticsBackend fromStorage(String value) {
        if (value == null) {
            return AUTO;
        }
        String normalized = value.trim().toLowerCase(Locale.ROOT);
        for (GboardKeypressHapticsBackend backend : values()) {
            if (backend.storageValue.equals(normalized)
                    || backend.name().toLowerCase(Locale.ROOT).equals(normalized)) {
                return backend;
            }
        }
        return AUTO;
    }
}
