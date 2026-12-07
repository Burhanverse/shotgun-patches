package dev.jason.gboardpatches.extension.flowmode;

import android.os.SystemClock;
import java.util.concurrent.atomic.AtomicLong;

/**
 * Lock-free packed Flow Mode haptic state shared between {@link GboardFlowModeRuntime}
 * and {@code GboardKeypressHapticsRuntime}.
 *
 * <p>Layout (64-bit {@link AtomicLong}):
 * <ul>
 *   <li>Bits 0..9: quantized flow level {@code 0..1000} (representing {@code 0.000f..1.000f})</li>
 *   <li>Bit 10: active flag ({@code 1} when active and level &gt; 0)</li>
 *   <li>Bits 11..63: timestamp in milliseconds ({@code elapsedRealtime() & ((1L &lt;&lt; 53) - 1)})</li>
 * </ul>
 */
public final class GboardFlowHapticsState {
    public static final long HOLD_MS = 350L;
    public static final long DECAY_END_MS = 1100L;

    private static final int LEVEL_SHIFT = 0;
    private static final long LEVEL_MASK = 0x3FFL; // 10 bits: 0..1023 (used 0..1000)
    private static final int ACTIVE_BIT = 10;
    private static final long ACTIVE_MASK = 1L << ACTIVE_BIT;
    private static final int TIME_SHIFT = 11;
    private static final long TIME_MASK = (1L << 53) - 1L;
    private static final int MAX_QUANTIZED = 1000;

    private static final AtomicLong PACKED = new AtomicLong(0L);

    private GboardFlowHapticsState() {}

    public static long pack(boolean active, float level, long nowMs) {
        if (!active || !Float.isFinite(level) || level <= 0f) {
            return 0L;
        }
        float clamped = Math.min(1f, Math.max(0f, level));
        long q = Math.round(clamped * MAX_QUANTIZED);
        if (q <= 0L) {
            return 0L;
        }
        if (q > MAX_QUANTIZED) {
            q = MAX_QUANTIZED;
        }
        long ts = Math.max(0L, nowMs) & TIME_MASK;
        return (ts << TIME_SHIFT) | ACTIVE_MASK | ((q & LEVEL_MASK) << LEVEL_SHIFT);
    }

    public static void publish(boolean active, float level, long nowMs) {
        PACKED.set(pack(active, level, nowMs));
    }

    public static void clear() {
        PACKED.set(0L);
    }

    public static float readDecayedLevel() {
        return readDecayedLevel(SystemClock.elapsedRealtime());
    }

    public static float readDecayedLevel(long nowMs) {
        return unpackDecayedLevel(PACKED.get(), nowMs);
    }

    static float unpackDecayedLevel(long packed, long nowMs) {
        if ((packed & ACTIVE_MASK) == 0L) {
            return 0f;
        }
        int q = (int) ((packed >>> LEVEL_SHIFT) & LEVEL_MASK);
        if (q <= 0) {
            return 0f;
        }
        if (q > MAX_QUANTIZED) {
            q = MAX_QUANTIZED;
        }
        long ts = (packed >>> TIME_SHIFT) & TIME_MASK;
        long nowMasked = Math.max(0L, nowMs) & TIME_MASK;
        long dt = nowMasked - ts;
        if (dt < 0L) {
            dt = 0L;
        }
        if (dt >= DECAY_END_MS) {
            return 0f;
        }
        float base = q / (float) MAX_QUANTIZED;
        if (dt <= HOLD_MS) {
            return base;
        }
        float decayFraction = 1f - ((dt - HOLD_MS) / (float) (DECAY_END_MS - HOLD_MS));
        return Math.max(0f, base * decayFraction);
    }
}
