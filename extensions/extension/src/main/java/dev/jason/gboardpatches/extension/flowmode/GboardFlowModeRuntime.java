package dev.jason.gboardpatches.extension.flowmode;

import android.content.Context;
import android.content.ContextWrapper;
import android.content.SharedPreferences;
import android.graphics.Color;
import android.inputmethodservice.InputMethodService;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.util.Log;
import android.view.View;
import android.view.ViewGroup;

import java.lang.ref.WeakReference;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.WeakHashMap;

import dev.jason.gboardpatches.extension.settings.GboardPatchesSettings;

public final class GboardFlowModeRuntime {
    private static final String TAG = "GboardFlowModeRuntime";
    private static final int TYPING_PULSE_KEY_CODE = -10043;
    private static final long INACTIVITY_TIMEOUT_MS = 1500L;

    private static final Map<ClassLoader, ReflectionHandles> HANDLES_BY_CLASSLOADER =
            Collections.synchronizedMap(new WeakHashMap<>());
    private static final Map<Object, State> STATES = new WeakHashMap<>();
    private static final Handler MAIN_HANDLER = new Handler(Looper.getMainLooper());

    private static final Object PREF_LOCK = new Object();
    private static volatile Context applicationContext;
    private static volatile WeakReference<InputMethodService> lastKnownService =
            new WeakReference<>(null);
    private static volatile Boolean cachedEnabled;
    private static volatile SharedPreferences observedPreferences;
    private static final SharedPreferences.OnSharedPreferenceChangeListener PREF_LISTENER =
            (preferences, key) -> {
                if (key == null || GboardFlowModeSettings.PREF_KEY_ENABLED.equals(key)) {
                    boolean enabled = GboardFlowModeSettings.readEnabled(preferences);
                    cachedEnabled = enabled;
                    if (!enabled) {
                        GboardFlowHapticsState.clear();
                    }
                }
            };

    private GboardFlowModeRuntime() {
    }

    private static final class ReflectionHandles {
        private volatile Field contextField;
        private volatile Field entryKeycodeField;
        private volatile Field entryPayloadField;

        ReflectionHandles(ClassLoader classLoader) {
            Field ctxField = null;
            for (String className : new String[]{"qmd", "qil", "pvf"}) {
                try {
                    Class<?> dispatcherClass = Class.forName(className, false, classLoader);
                    for (Field field : dispatcherClass.getDeclaredFields()) {
                        if (Context.class.isAssignableFrom(field.getType())) {
                            field.setAccessible(true);
                            ctxField = field;
                            break;
                        }
                    }
                    if (ctxField != null) break;
                } catch (Throwable ignored) {
                }
            }
            contextField = ctxField;

            Field codeField = null;
            Field payloadField = null;
            for (String className : new String[]{"qey", "qbc", "pnu"}) {
                try {
                    Class<?> actionEntryClass = Class.forName(className, false, classLoader);
                    try {
                        Field c = actionEntryClass.getDeclaredField("c");
                        if (c.getType() == int.class) {
                            c.setAccessible(true);
                            codeField = c;
                        }
                    } catch (Throwable ignored) {
                    }
                    try {
                        Field e = actionEntryClass.getDeclaredField("e");
                        e.setAccessible(true);
                        payloadField = e;
                    } catch (Throwable ignored) {
                    }
                    if (codeField != null && payloadField != null) break;
                } catch (Throwable ignored) {
                }
            }
            entryKeycodeField = codeField;
            entryPayloadField = payloadField;
        }

        Context extractContext(Object dispatcher) {
            if (dispatcher != null) {
                if (contextField == null) {
                    for (Field field : dispatcher.getClass().getDeclaredFields()) {
                        if (Context.class.isAssignableFrom(field.getType())) {
                            field.setAccessible(true);
                            contextField = field;
                            break;
                        }
                    }
                }
                if (contextField != null) {
                    try {
                        Object obj = contextField.get(dispatcher);
                        if (obj instanceof Context ctx) {
                            return ctx;
                        }
                    } catch (Throwable ignored) {
                    }
                }
            }
            return null;
        }

        int extractKeycode(Object actionData) {
            if (actionData == null) {
                return 0;
            }
            if (entryKeycodeField == null) {
                try {
                    Field c = actionData.getClass().getDeclaredField("c");
                    if (c.getType() == int.class) {
                        c.setAccessible(true);
                        entryKeycodeField = c;
                    }
                } catch (Throwable ignored) {
                }
            }
            if (entryKeycodeField != null) {
                try {
                    return entryKeycodeField.getInt(actionData);
                } catch (Throwable ignored) {
                }
            }
            return 0;
        }

        String extractPayload(Object actionData) {
            if (actionData == null) {
                return null;
            }
            if (entryPayloadField == null) {
                try {
                    Field e = actionData.getClass().getDeclaredField("e");
                    e.setAccessible(true);
                    entryPayloadField = e;
                } catch (Throwable ignored) {
                }
            }
            if (entryPayloadField != null) {
                try {
                    Object val = entryPayloadField.get(actionData);
                    return val instanceof CharSequence cs ? cs.toString() : (val != null ? val.toString() : null);
                } catch (Throwable ignored) {
                }
            }
            return null;
        }
    }

    private static ReflectionHandles handles(ClassLoader classLoader) {
        if (classLoader == null) {
            return null;
        }
        synchronized (HANDLES_BY_CLASSLOADER) {
            ReflectionHandles existing = HANDLES_BY_CLASSLOADER.get(classLoader);
            if (existing != null) {
                return existing;
            }
            ReflectionHandles created = new ReflectionHandles(classLoader);
            HANDLES_BY_CLASSLOADER.put(classLoader, created);
            return created;
        }
    }

    private static Context resolveApplicationContext() {
        Context cached = applicationContext;
        if (cached != null) {
            return cached;
        }
        Context reflected = reflectedContext("android.app.ActivityThread", "currentApplication");
        if (reflected == null) {
            reflected = reflectedContext("android.app.AppGlobals", "getInitialApplication");
        }
        if (reflected != null) {
            applicationContext = reflected;
        }
        return reflected;
    }

    private static Context reflectedContext(String className, String methodName) {
        try {
            Method method = Class.forName(className).getDeclaredMethod(methodName);
            method.setAccessible(true);
            Object application = method.invoke(null);
            if (application instanceof Context ctx) {
                Context app = ctx.getApplicationContext();
                return app != null ? app : ctx;
            }
        } catch (Throwable ignored) {
        }
        return null;
    }

    public static boolean onGestureDispatch(
            Object gestureDispatcher,
            Object actionType,
            Object actionData,
            Object softKeyDef) {

        try {
            if (actionType == null) {
                return false;
            }
            String actionName = actionType.toString();
            if (!"PRESS".equals(actionName) && !"DOWN".equals(actionName) && !"TAP".equals(actionName)) {
                return false;
            }

            ClassLoader classLoader = gestureDispatcher != null
                    ? gestureDispatcher.getClass().getClassLoader()
                    : (softKeyDef != null ? softKeyDef.getClass().getClassLoader() : null);

            ReflectionHandles handles = classLoader != null ? handles(classLoader) : null;
            Context context = handles != null ? handles.extractContext(gestureDispatcher) : resolveApplicationContext();

            if (context == null || !GboardPatchesSettings.isUserUnlocked(context)) {
                return false;
            }

            if (!isEnabledCached(context)) {
                GboardFlowHapticsState.clear();
                return false;
            }

            InputMethodService resolved = inputMethodService(context);
            if (resolved != null) {
                lastKnownService = new WeakReference<>(resolved);
            } else {
                resolved = lastKnownService.get();
            }
            if (resolved == null) {
                return false;
            }
            final InputMethodService service = resolved;

            int rawKeycode = handles != null ? handles.extractKeycode(actionData) : 0;
            String text = handles != null ? handles.extractPayload(actionData) : null;

            int effectiveCode = mapKey(rawKeycode, text);

            Object keyToken = service;
            State state;
            synchronized (STATES) {
                state = STATES.get(keyToken);
                if (state == null) {
                    state = new State();
                    state.color = resolveThemeColor(context);
                    state.transparency = 0.65;
                    state.exclusion = 0.33;
                    STATES.put(keyToken, state);
                }
            }

            final State currentState = state;
            currentState.activeService = service;
            boolean wasFlowing = state.detector.isFlowing();
            boolean flowing = state.detector.onKey(effectiveCode, SystemClock.elapsedRealtimeNanos());

            MAIN_HANDLER.removeCallbacks(state.inactivityReset);
            if (flowing) {
                GboardFlowHapticsState.publish(
                        true,
                        state.detector.flowLevel(),
                        SystemClock.elapsedRealtime());
                MAIN_HANDLER.post(state.showTask);
            } else if (wasFlowing) {
                GboardFlowHapticsState.clear();
                hide(currentState);
            }
            MAIN_HANDLER.postDelayed(state.inactivityReset, INACTIVITY_TIMEOUT_MS);
        } catch (Throwable throwable) {
            Log.w(TAG, "Error in onGestureDispatch", throwable);
        }

        return false;
    }

    private static int mapKey(int keyCode, String text) {
        if (" ".equals(text)) {
            return 62;
        }
        if ("\n".equals(text)) {
            return 66;
        }
        if (keyCode > 0) {
            switch (keyCode) {
                case 55:
                case 56:
                case 59:
                case 60:
                case 62:
                case 66:
                case 67:
                    return keyCode;
                default:
                    return TYPING_PULSE_KEY_CODE;
            }
        }
        if (text != null && !text.isEmpty()) {
            return TYPING_PULSE_KEY_CODE;
        }
        return keyCode;
    }

    private static int resolveThemeColor(Context context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && context != null) {
            try {
                return context.getColor(android.R.color.system_accent1_200);
            } catch (Throwable ignored) {
            }
        }
        return Color.parseColor("#4285F4");
    }

    private static InputMethodService inputMethodService(Context context) {
        java.util.IdentityHashMap<Context, Boolean> visited = new java.util.IdentityHashMap<>();
        while (context != null && visited.put(context, Boolean.TRUE) == null) {
            if (context instanceof InputMethodService service) {
                return service;
            }
            if (!(context instanceof ContextWrapper wrapper)) {
                return null;
            }
            context = wrapper.getBaseContext();
        }
        return null;
    }

    public static void onSettingsChanged(Context context) {
        if (context == null) {
            return;
        }
        try {
            SharedPreferences preferences = GboardPatchesSettings.preferencesOrNull(context);
            if (preferences != null) {
                ensureListener(preferences);
                boolean enabled = GboardFlowModeSettings.readEnabled(preferences);
                cachedEnabled = enabled;
                if (!enabled) {
                    GboardFlowHapticsState.clear();
                }
            }
        } catch (Throwable ignored) {
        }
    }

    static void resetForTest() {
        synchronized (PREF_LOCK) {
            if (observedPreferences != null) {
                try {
                    observedPreferences.unregisterOnSharedPreferenceChangeListener(PREF_LISTENER);
                } catch (Throwable ignored) {
                }
            }
            observedPreferences = null;
            cachedEnabled = null;
        }
        GboardFlowHapticsState.clear();
    }

    private static boolean isEnabledCached(Context context) {
        Boolean cached = cachedEnabled;
        if (cached != null) {
            return cached;
        }
        SharedPreferences preferences = GboardPatchesSettings.preferencesOrNull(context);
        if (preferences == null) {
            return false;
        }
        ensureListener(preferences);
        boolean enabled = GboardFlowModeSettings.readEnabled(preferences);
        cachedEnabled = enabled;
        return enabled;
    }

    private static void ensureListener(SharedPreferences preferences) {
        if (observedPreferences == preferences) {
            return;
        }
        synchronized (PREF_LOCK) {
            if (observedPreferences != preferences) {
                if (observedPreferences != null) {
                    try {
                        observedPreferences.unregisterOnSharedPreferenceChangeListener(PREF_LISTENER);
                    } catch (Throwable ignored) {
                    }
                }
                observedPreferences = preferences;
                preferences.registerOnSharedPreferenceChangeListener(PREF_LISTENER);
            }
        }
    }

    private static void hide(State state) {
        if (state == null) return;
        GboardFlowHapticsState.clear();
        MAIN_HANDLER.removeCallbacks(state.inactivityReset);
        GboardFlowModeOverlay overlay = state.overlay.get();
        state.overlay = new WeakReference<>(null);
        if (overlay != null) {
            Runnable closeTask = () -> {
                try {
                    overlay.close();
                } catch (Throwable ignored) {
                }
            };
            if (Looper.myLooper() == Looper.getMainLooper()) {
                closeTask.run();
            } else {
                MAIN_HANDLER.post(closeTask);
            }
        }
    }

    private static void show(InputMethodService service, State state) {
        if (!state.detector.isFlowing() || service.getWindow() == null
                || service.getWindow().getWindow() == null) {
            return;
        }
        View decor = service.getWindow().getWindow().getDecorView();
        View body = findBody(decor);
        if (body == null || !body.isAttachedToWindow() || !service.isInputViewShown()) {
            return;
        }
        GboardFlowModeOverlay overlay = state.overlay.get();
        if (overlay == null || !overlay.isForBody(body)) {
            if (overlay != null) {
                overlay.close();
            }
            overlay = new GboardFlowModeOverlay(service, body, state.color, state.transparency, state.exclusion);
            service.getWindow().addContentView(overlay, new ViewGroup.LayoutParams(-1, -1));
            overlay.setAlpha(0f);
            overlay.animate().alpha(1f).setDuration(250).start();
            state.overlay = new WeakReference<>(overlay);
        }
        overlay.pulse();
    }

    static View findBody(View root) {
        if (root == null) return null;
        List<View> candidates = new ArrayList<>();
        collectCandidates(root, candidates);
        View best = null;
        int bestScore = Integer.MIN_VALUE;
        int bestHeight = -1;
        for (View candidate : candidates) {
            int score = scoreCandidate(candidate);
            int height = Math.max(candidate.getHeight(), candidate.getMeasuredHeight());
            if (score > bestScore || (score == bestScore && height > bestHeight)) {
                best = candidate;
                bestScore = score;
                bestHeight = height;
            }
        }
        if (best != null) {
            return best;
        }
        return root.findViewById(android.R.id.inputArea);
    }

    private static void collectCandidates(View view, List<View> candidates) {
        if (view == null) return;
        if (isCandidate(view)) {
            candidates.add(view);
        }
        if (view instanceof ViewGroup group) {
            for (int i = 0; i < group.getChildCount(); i++) {
                collectCandidates(group.getChildAt(i), candidates);
            }
        }
    }

    private static boolean isCandidate(View view) {
        Object tag = view.getTag();
        if (tag instanceof String str && str.contains("keyboard-body-area")) {
            return true;
        }
        return view.getClass().getName().endsWith("SoftKeyboardView");
    }

    private static int scoreCandidate(View view) {
        int score = 0;
        if (view.getVisibility() == View.VISIBLE) {
            score += 1000;
        }
        Object tag = view.getTag();
        if (tag instanceof String str) {
            if (str.contains("keyboard-outline-bottom")) {
                score += 500;
            }
            if (str.contains("keyboard-body-area")) {
                score += 300;
            }
        }
        if (view.getClass().getName().endsWith("SoftKeyboardView")) {
            score += 100;
        }
        if (isHeaderOrFastAccess(view)) {
            score -= 5000;
        }
        return score;
    }

    private static boolean isHeaderOrFastAccess(View view) {
        if (view == null) return false;
        Object tag = view.getTag();
        if (tag instanceof String str) {
            String lower = str.toLowerCase(Locale.ROOT);
            if (lower.contains("fast-access") || lower.contains("fast_access")
                    || lower.contains("access-point") || lower.contains("access_point")
                    || lower.contains("header")) {
                return true;
            }
        }
        if (view instanceof ViewGroup group) {
            for (int i = 0; i < group.getChildCount(); i++) {
                if (isHeaderOrFastAccess(group.getChildAt(i))) {
                    return true;
                }
            }
        }
        return false;
    }

    private static final class State {
        final GboardFlowModeDetector detector = new GboardFlowModeDetector();
        WeakReference<GboardFlowModeOverlay> overlay = new WeakReference<>(null);
        volatile InputMethodService activeService;
        final Runnable showTask = () -> {
            InputMethodService service = activeService;
            if (service == null) {
                return;
            }
            try {
                show(service, this);
            } catch (Throwable t) {
                detector.reset();
                GboardFlowHapticsState.clear();
                hide(this);
            }
        };
        final Runnable inactivityReset = () -> {
            detector.reset();
            GboardFlowHapticsState.clear();
            hide(this);
        };
        double transparency = 0.65;
        double exclusion = 0.33;
        int color = Color.parseColor("#4285F4");
    }
}
