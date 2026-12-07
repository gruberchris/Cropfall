package org.chrisgruber.cropfall.client.ui;

import static org.junit.jupiter.api.Assertions.*;
import org.junit.jupiter.api.Test;

/**
 * Behavior pins for the A3.12 HUD motion state machine. Everything runs on accumulated dt (no
 * wall clock), so every assertion here is exact and deterministic: timers land on their constants,
 * eased values converge exactly, rings never exceed their bounds.
 */
class HudMotionTest {

    private static void step(HudMotion m, float seconds) {
        // 60 fps steps like the real loop; fractional remainders included via a final short step.
        int full = (int) (seconds * 60);
        for (int i = 0; i < full; i++) m.update(1f / 60f);
        float rem = seconds - full / 60f;
        if (rem > 0) m.update(rem);
    }

    @Test
    void updateIgnoresNonPositiveDt() {
        HudMotion m = new HudMotion();
        m.update(0f);
        m.update(-1f);
        assertEquals(0f, m.introProgress(), 0f, "non-positive dt must not advance session time");
    }

    @Test
    void introRunsExactlyOneDurationThenStaysAtOne() {
        HudMotion m = new HudMotion();
        assertEquals(0f, m.introProgress(), 0f);
        step(m, HudMotion.INTRO_DURATION_S * 0.5f);
        assertTrue(m.introProgress() > 0.4f && m.introProgress() < 0.6f, "intro must be linear in dt");
        step(m, HudMotion.INTRO_DURATION_S); // well past the end
        assertEquals(1f, m.introProgress(), 0f, "intro progress clamps at exactly 1");
    }

    @Test
    void coinSeedDoesNotAnimateButTargetChangesTickUpAndLandExactly() {
        HudMotion m = new HudMotion();
        m.seedCoins(500); // loaded save: display starts AT the balance, no replayed earn
        assertEquals(500, m.displayedCoins());

        m.setCoinTarget(560);
        step(m, 0.1f);
        long mid = m.displayedCoins();
        assertTrue(mid > 500 && mid < 560, "coins must tick up gradually, was " + mid);

        step(m, 5f); // generous time: the ease must converge EXACTLY, not asymptotically stall
        assertEquals(560, m.displayedCoins());

        // Spending ticks down just as exactly.
        m.setCoinTarget(100);
        step(m, 5f);
        assertEquals(100, m.displayedCoins());

        // Small gains still land (the >=1-per-frame floor), including a gain of exactly 1.
        m.setCoinTarget(101);
        step(m, 1f);
        assertEquals(101, m.displayedCoins());
    }

    @Test
    void xpEasesTowardTargetAndSnapsOnLevelWrap() {
        HudMotion m = new HudMotion();
        m.syncXp(30, 1); // first sync seeds without animation
        assertEquals(0.3f, m.xpFraction(), 1e-6f);

        // XP gain eases: mid-flight it is between old and new, then converges exactly.
        m.syncXp(80, 1);
        step(m, 0.05f);
        float mid = m.xpFraction();
        assertTrue(mid > 0.3f && mid < 0.8f, "XP fill must ease, was " + mid);
        step(m, 2f);
        assertEquals(0.8f, m.xpFraction(), 1e-3f);

        // Level-up wraps the fraction to ~0: the bar must SNAP, never sweep backwards through
        // the whole range (that would read as the fill draining).
        m.syncXp(105, 2);
        assertEquals(0.05f, m.xpFraction(), 1e-6f, "level wrap must snap the fill instantly");

        // Same-level syncs keep easing normally afterwards.
        m.syncXp(150, 2);
        step(m, 2f);
        assertEquals(0.5f, m.xpFraction(), 1e-3f);
    }

    @Test
    void toastRingHoldsFourFadesInOutAndExpires() {
        HudMotion m = new HudMotion();
        for (int i = 1; i <= 4; i++) m.pushToast("TOAST " + i);
        assertEquals(4, m.activeToastCount());
        // Oldest-first display order.
        assertEquals("TOAST 1", m.toastText(0));
        assertEquals("TOAST 4", m.toastText(3));

        // A fifth push replaces the oldest — the ring never exceeds TOAST_MAX.
        m.pushToast("TOAST 5");
        assertEquals(4, m.activeToastCount());
        assertEquals("TOAST 2", m.toastText(0));
        assertEquals("TOAST 5", m.toastText(3));

        // Fade-in: a fresh toast is partially transparent (age > 0 after one step), then reaches
        // full opacity.
        step(m, 1f / 60f);
        float fresh = m.toastAlpha(3);
        assertTrue(fresh > 0f && fresh < 1f, "fresh toast must fade in, alpha=" + fresh);
        step(m, 0.3f);
        assertEquals(1f, m.toastAlpha(3), 1e-4f);

        // Expiry: nothing survives TOAST_LIFETIME_S; dead slots read "" / 0.
        step(m, HudMotion.TOAST_LIFETIME_S + 0.1f);
        assertEquals(0, m.activeToastCount());
        assertEquals("", m.toastText(0));
        assertEquals(0f, m.toastAlpha(0), 0f);

        // Truncation bounds the worst-case text length.
        m.pushToast("X".repeat(100));
        assertEquals(HudMotion.TOAST_MAX_CHARS, m.toastText(0).length());
    }

    @Test
    void slotPulseDecaysToExactlyZeroAndOutOfRangeIsIgnored() {
        HudMotion m = new HudMotion();
        m.pulseSlot(2);
        assertEquals(1f, m.slotPulse(2), 0f);
        step(m, HudMotion.SLOT_PULSE_S * 0.5f);
        float mid = m.slotPulse(2);
        assertTrue(mid > 0.3f && mid < 0.7f, "pulse must decay roughly linearly, was " + mid);
        step(m, HudMotion.SLOT_PULSE_S); // past the end
        assertEquals(0f, m.slotPulse(2), 0f, "pulse must settle on exactly zero");

        // Re-pulsing restarts at full intensity.
        m.pulseSlot(2);
        step(m, HudMotion.SLOT_PULSE_S * 0.8f);
        m.pulseSlot(2);
        assertEquals(1f, m.slotPulse(2), 0f);

        // Out-of-range slots are ignored everywhere (no crash, no phantom pulses).
        m.pulseSlot(-1);
        m.pulseSlot(HudMotion.SLOT_COUNT);
        assertEquals(0f, m.slotPulse(-1), 0f);
        assertEquals(0f, m.slotPulse(HudMotion.SLOT_COUNT), 0f);

        // Other slots are unaffected by a pulse on one slot.
        m.pulseSlot(0);
        assertEquals(0f, m.slotPulse(4), 0f);
    }

    @Test
    void labelPoolRingsAtMaxLabelsRisesAndFadesOut() {
        HudMotion m = new HudMotion();
        for (int i = 1; i <= HudMotion.LABEL_MAX + 3; i++) {
            m.pushLabel(i, 0.9f, 0f, "+1 CROP" + i, 1f, 0.88f, 0.25f);
        }
        assertEquals(HudMotion.LABEL_MAX, m.activeLabelCount(), "label pool must cap at LABEL_MAX");
        // Oldest-first: the first three pushes were replaced by the tail of the ring.
        assertEquals("+1 CROP4", m.labelText(0));

        // Labels rise while alive and fade out ending exactly at expiry.
        float y0 = m.labelWy(0);
        step(m, 0.5f);
        assertTrue(m.labelWy(0) > y0, "label must rise over its life");
        float aMid = m.labelAlpha(0);
        assertTrue(aMid > 0f && aMid < 1f, "label must fade as it ages, alpha=" + aMid);
        step(m, HudMotion.LABEL_LIFETIME_S);
        assertEquals(0, m.activeLabelCount(), "labels must expire exactly on schedule");

        // Display indices stay compact after early expiries (no dead-slot gaps).
        HudMotion m2 = new HudMotion();
        m2.pushLabel(0, 0.9f, 0, "OLD", 1, 1, 1);
        step(m2, HudMotion.LABEL_LIFETIME_S + 0.1f); // OLD expires
        m2.pushLabel(0, 0.9f, 0, "NEW", 1, 1, 1);
        assertEquals(1, m2.activeLabelCount());
        assertEquals("NEW", m2.labelText(0));
        assertFalse(Float.isNaN(m2.labelWx(0)));

        // Truncation bounds the worst-case text length; empty/null pushes are ignored.
        m2.pushLabel(0, 0.9f, 0, "Y".repeat(50), 1, 1, 1);
        assertEquals(HudMotion.LABEL_MAX_CHARS, m2.labelText(1).length());
        int before = m2.activeLabelCount();
        m2.pushLabel(0, 0.9f, 0, "", 1, 1, 1);
        m2.pushLabel(0, 0.9f, 0, null, 1, 1, 1);
        assertEquals(before, m2.activeLabelCount());
    }
}