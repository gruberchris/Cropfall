package org.chrisgruber.cropfall.client.ui;

/**
 * A3.12 HUD motion state: every animated HUD value in one deterministic place.
 *
 * <p>All timers run on accumulated frame dt (never a wall clock), so tests can step time exactly
 * and the animations are frame-rate independent. The builder reads this once per frame; nothing
 * here draws anything or touches Vulkan — it is pure state, which keeps the motion rules
 * unit-testable without a GPU.
 *
 * <p>What it owns:
 * <ul>
 *   <li><b>Intro</b>: a ~600 ms fade/slide-in of the HUD panels on session start.</li>
 *   <li><b>Coin counter tick-up</b>: displayed coins ease toward the real balance (seeded without
 *       animation so loading a save never replays an earn).</li>
 *   <li><b>XP bar easing</b>: the fill glides toward the true fraction and SNAPS on level wrap,
 *       so a level-up never sweeps the bar backwards.</li>
 *   <li><b>Toasts</b>: a ring of at most {@link #TOAST_MAX} short messages (~3.8 s each).</li>
 *   <li><b>Hotbar slot pulses</b>: a ~200 ms highlight when a tool is chosen by key or click.</li>
 *   <li><b>Floating labels</b>: world-anchored "+1 CROP" texts (max {@link #LABEL_MAX}) that the
 *       renderer projects to screen space each frame; they rise and fade out here.</li>
 * </ul>
 */
public final class HudMotion {

    /** Intro fade/slide duration in seconds of session time. */
    public static final float INTRO_DURATION_S = 0.6f;

    /** Toast ring size: pushing a fifth toast replaces the oldest. */
    public static final int TOAST_MAX = 4;
    /** Lifetime of one toast, including its fade-in/out (seconds). */
    public static final float TOAST_LIFETIME_S = 3.8f;
    /**
     * Toast text is truncated to this many characters (bounds the worst-case quad cost). 40 keeps
     * every shipped message intact — the longest are "CAN EMPTY - CLICK THE POND TO REFILL" (36)
     * and "NO &lt;CROP&gt; SEEDS - BUY AT MARKET [S]" (35 with PUMPKIN).
     */
    public static final int TOAST_MAX_CHARS = 40;

    /** Hotbar slot pulse duration in seconds; intensity decays linearly to exactly zero. */
    public static final float SLOT_PULSE_S = 0.2f;
    /** Number of hotbar slots that can pulse (matches HudBuilder.TOTAL_SLOTS). */
    public static final int SLOT_COUNT = 5;

    /** Floating-label pool size and lifetime (seconds); labels rise while alive. */
    public static final int LABEL_MAX = 12;
    public static final float LABEL_LIFETIME_S = 1.4f;
    /** World-unit rise speed of a floating label. */
    public static final float LABEL_RISE_PER_S = 0.9f;
    /** Label text truncation bound (bounds the worst-case quad cost). */
    public static final int LABEL_MAX_CHARS = 16;

    private static final class Toast {
        boolean active;
        String text = "";
        float ageS;
    }

    private static final class Label {
        boolean active;
        float wx, wy, wz;
        String text = "";
        float r, g, b;
        float ageS;
    }

    /** Seconds of accumulated session time (drives the intro). */
    private float sessionTimeS;

    // Coin tick-up state.
    private long displayedCoins;
    private long coinTarget;

    // XP easing state.
    private float xpFraction;
    private float xpTargetFraction;
    private int lastLevel = 1;
    private boolean xpSeeded;

    private final Toast[] toasts = new Toast[TOAST_MAX];
    private int toastCursor;
    private final float[] slotPulse = new float[SLOT_COUNT];
    private final Label[] labels = new Label[LABEL_MAX];
    private int labelCursor;

    public HudMotion() {
        for (int i = 0; i < TOAST_MAX; i++) toasts[i] = new Toast();
        for (int i = 0; i < LABEL_MAX; i++) labels[i] = new Label();
    }

    /** Advances every timer; call once per frame with the same clamped dt the camera uses. */
    public void update(float dt) {
        if (!(dt > 0f)) return; // ignore zero/negative/NaN steps, like Camera.update
        sessionTimeS += dt;

        // Coin tick-up: exponential approach with a floor of 1 coin per frame so small gains and
        // the final step always land exactly on the target.
        long diff = coinTarget - displayedCoins;
        if (diff != 0) {
            long step = Math.max(1L, (long) (Math.abs(diff) * Math.min(1.0f, dt * 6.0)));
            if (step >= Math.abs(diff)) {
                displayedCoins = coinTarget;
            } else {
                displayedCoins += diff > 0 ? step : -step;
            }
        }

        // XP fill eases toward its target.
        float k = 1f - (float) Math.exp(-dt * 8.0);
        xpFraction += (xpTargetFraction - xpFraction) * k;
        if (Math.abs(xpTargetFraction - xpFraction) < 1e-3f) xpFraction = xpTargetFraction;

        for (int i = 0; i < TOAST_MAX; i++) {
            Toast t = toasts[i];
            if (!t.active) continue;
            t.ageS += dt;
            if (t.ageS >= TOAST_LIFETIME_S) t.active = false;
        }
        for (int i = 0; i < SLOT_COUNT; i++) {
            if (slotPulse[i] > 0f) slotPulse[i] = Math.max(0f, slotPulse[i] - dt / SLOT_PULSE_S);
        }
        for (Label l : labels) {
            if (!l.active) continue;
            l.ageS += dt;
            if (l.ageS >= LABEL_LIFETIME_S) {
                l.active = false;
                continue;
            }
            l.wy += LABEL_RISE_PER_S * dt; // drift upward while alive
        }
    }

    /** Seeds the coin display without animation (loading a save must not replay an earn). */
    public void seedCoins(long coins) {
        displayedCoins = coins;
        coinTarget = coins;
    }

    /** Points the tick-up at the real balance; call every frame with {@code farm.coins}. */
    public void setCoinTarget(long coins) {
        coinTarget = coins;
    }

    /** The animated balance to display (converges exactly onto the target). */
    public long displayedCoins() {
        return displayedCoins;
    }

    /**
     * Syncs the XP bar with the sim. The first call seeds without animation; a level increase
     * SNAPS the fill to its new position (the bar wraps 1 -> 0 on level-up and must never sweep
     * backwards); otherwise the target is stored and {@link #update} eases toward it.
     */
    public void syncXp(long xp, int level) {
        float target = ((xp % 100L) / 100.0f);
        if (!xpSeeded) {
            xpSeeded = true;
            xpFraction = target;
        } else if (level > lastLevel) {
            xpFraction = target; // wrap snap: no backwards sweep on level-up
        }
        xpTargetFraction = target;
        lastLevel = Math.max(lastLevel, level);
    }

    /** The eased XP fill fraction the HUD paints. */
    public float xpFraction() {
        return xpFraction;
    }

    /** Intro progress 0..1 over {@link #INTRO_DURATION_S} of session time. */
    public float introProgress() {
        return Math.min(1f, sessionTimeS / INTRO_DURATION_S);
    }

    /** Queues a toast (truncated to {@link #TOAST_MAX_CHARS}); the oldest is replaced when full. */
    public void pushToast(String text) {
        if (text == null || text.isEmpty()) return;
        Toast t = toasts[toastCursor];
        toastCursor = (toastCursor + 1) % TOAST_MAX;
        t.active = true;
        t.ageS = 0f;
        t.text = text.length() > TOAST_MAX_CHARS ? text.substring(0, TOAST_MAX_CHARS) : text;
    }

    /** Number of live toasts (0..{@link #TOAST_MAX}). */
    public int activeToastCount() {
        int n = 0;
        for (Toast t : toasts) if (t.active) n++;
        return n;
    }

    /** Toast text by display index (0 = oldest live toast, compacted over dead slots). */
    public String toastText(int i) {
        int idx = nthLiveToast(i);
        return idx < 0 ? "" : toasts[idx].text;
    }

    /**
     * Toast opacity 0..1: quick fade-in, hold, then a fade-out ending exactly at expiry so a
     * toast never pops out of existence mid-frame. Dead slots read as 0.
     */
    public float toastAlpha(int i) {
        int idx = nthLiveToast(i);
        if (idx < 0) return 0f;
        Toast t = toasts[idx];
        float fadeIn = Math.min(1f, t.ageS / 0.25f);
        float fadeOut = Math.min(1f, (TOAST_LIFETIME_S - t.ageS) / 0.6f);
        return Math.max(0f, Math.min(fadeIn, fadeOut));
    }

    /** Ring index of the n-th live toast in oldest-first order, or -1 when there is none. */
    private int nthLiveToast(int n) {
        // The ring cursor points at the next slot to overwrite (= the oldest), so walking forward
        // from it visits live toasts oldest -> newest; dead slots are skipped, keeping display
        // indices compact even after early expiries.
        int seen = 0;
        for (int k = 0; k < TOAST_MAX; k++) {
            int idx = (toastCursor + k) % TOAST_MAX;
            if (toasts[idx].active && seen++ == n) return idx;
        }
        return -1;
    }

    /** Starts (or restarts) the ~200 ms pulse on hotbar slot {@code slot}; out-of-range is ignored. */
    public void pulseSlot(int slot) {
        if (slot >= 0 && slot < SLOT_COUNT) slotPulse[slot] = 1f;
    }

    /** Slot pulse intensity 0..1 (decays linearly to exactly zero). */
    public float slotPulse(int slot) {
        return (slot >= 0 && slot < SLOT_COUNT) ? slotPulse[slot] : 0f;
    }

    /**
     * Spawns a world-anchored floating label (e.g. "+1 WHEAT"); the pool is a ring, so a 13th
     * label replaces the oldest. Text is truncated to {@link #LABEL_MAX_CHARS}.
     */
    public void pushLabel(float wx, float wy, float wz, String text, float r, float g, float b) {
        if (text == null || text.isEmpty()) return;
        Label l = labels[labelCursor];
        labelCursor = (labelCursor + 1) % LABEL_MAX;
        l.active = true;
        l.ageS = 0f;
        l.wx = wx;
        l.wy = wy;
        l.wz = wz;
        l.r = r;
        l.g = g;
        l.b = b;
        l.text = text.length() > LABEL_MAX_CHARS ? text.substring(0, LABEL_MAX_CHARS) : text;
    }

    /** Number of live floating labels (0..{@link #LABEL_MAX}). */
    public int activeLabelCount() {
        int n = 0;
        for (Label l : labels) if (l.active) n++;
        return n;
    }

    /** Label world X by display index (0 = oldest live label, compacted over dead slots). */
    public float labelWx(int i) {
        int idx = nthLiveLabel(i);
        return idx < 0 ? Float.NaN : labels[idx].wx;
    }

    /** Label world Y by display index (rises over its life while active). */
    public float labelWy(int i) {
        int idx = nthLiveLabel(i);
        return idx < 0 ? Float.NaN : labels[idx].wy;
    }

    /** Label world Z by display index. */
    public float labelWz(int i) {
        int idx = nthLiveLabel(i);
        return idx < 0 ? Float.NaN : labels[idx].wz;
    }

    /** Label text by display index; "" when there is no such live label. */
    public String labelText(int i) {
        int idx = nthLiveLabel(i);
        return idx < 0 ? "" : labels[idx].text;
    }

    /** Label tint red by display index. */
    public float labelR(int i) {
        int idx = nthLiveLabel(i);
        return idx < 0 ? 0f : labels[idx].r;
    }

    /** Label tint green by display index. */
    public float labelG(int i) {
        int idx = nthLiveLabel(i);
        return idx < 0 ? 0f : labels[idx].g;
    }

    /** Label tint blue by display index. */
    public float labelB(int i) {
        int idx = nthLiveLabel(i);
        return idx < 0 ? 0f : labels[idx].b;
    }

    /** Label opacity 0..1: holds, then fades out ending exactly at expiry. Dead slots read as 0. */
    public float labelAlpha(int i) {
        int idx = nthLiveLabel(i);
        if (idx < 0) return 0f;
        Label l = labels[idx];
        float t = l.ageS / LABEL_LIFETIME_S;
        return Math.max(0f, 1f - t * t); // quadratic fade: readable early, gentle exit
    }

    /** Ring index of the n-th live label in oldest-first order, or -1 when there is none. */
    private int nthLiveLabel(int n) {
        int seen = 0;
        for (int k = 0; k < LABEL_MAX; k++) {
            int idx = (labelCursor + k) % LABEL_MAX;
            if (labels[idx].active && seen++ == n) return idx;
        }
        return -1;
    }
}