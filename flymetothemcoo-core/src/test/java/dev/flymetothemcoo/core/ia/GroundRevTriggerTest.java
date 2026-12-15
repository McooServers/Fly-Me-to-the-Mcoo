package dev.flymetothemcoo.core.ia;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

/** Space / W+Shift rev cue contract (P6-7 batch 13 issue 4). */
class GroundRevTriggerTest {
    private static final float DT = 0.05f;

    @Test
    void tapCompletesOnePullThenFadesOut() {
        GroundRevTrigger trigger = new GroundRevTrigger();
        trigger.tick(true, true, DT);
        assertTrue(trigger.active());
        assertTrue(trigger.justStarted());
        trigger.tick(true, true, DT);
        // Release after a short tap: the minimum pull must finish before the fade starts.
        trigger.tick(false, true, DT);
        float peak = 0f;
        for (int tick = 0; tick < 20; tick++) {
            peak = Math.max(peak, trigger.targetPitch());
            trigger.tick(false, true, DT);
        }
        assertFalse(trigger.active(), "tap must finish and stop");
        assertEquals(0f, trigger.targetVolume(), 1.0E-4f);
        assertTrue(trigger.holdSeconds() >= GroundRevTrigger.MIN_HOLD_SECONDS,
                "tap must complete the minimum pull: " + trigger.holdSeconds());
        assertTrue(peak > 1.05f, "tap must audibly pull: " + peak);
    }

    @Test
    void holdingContinuouslyRaisesPitchAndKeepsTheVoiceAlive() {
        GroundRevTrigger trigger = new GroundRevTrigger();
        for (int tick = 0; tick < 20; tick++) {
            trigger.tick(true, true, DT);
        }
        float atOne = trigger.targetPitch();
        for (int tick = 0; tick < 20; tick++) {
            trigger.tick(true, true, DT);
        }
        float atTwo = trigger.targetPitch();
        float minAroundThree = Float.MAX_VALUE;
        float maxAroundThree = -Float.MAX_VALUE;
        for (int tick = 0; tick < 20; tick++) {
            trigger.tick(true, true, DT);
            minAroundThree = Math.min(minAroundThree, trigger.targetPitch());
            maxAroundThree = Math.max(maxAroundThree, trigger.targetPitch());
        }
        float atThree = trigger.targetPitch();
        assertTrue(trigger.active(), "holding must keep the voice alive");
        assertTrue(atTwo > atOne + 0.02f, "1s=" + atOne + " 2s=" + atTwo);
        assertTrue(atThree > atTwo + 0.005f, "2s=" + atTwo + " 3s=" + atThree);
        assertTrue(maxAroundThree - minAroundThree > 0.001f,
                "long hold must breathe instead of a frozen pitch");
    }

    @Test
    void releaseFadesPitchAndVolumeSmoothly() {
        GroundRevTrigger trigger = new GroundRevTrigger();
        for (int tick = 0; tick < 40; tick++) {
            trigger.tick(true, true, DT);
        }
        float heldPitch = trigger.targetPitch();
        float heldVolume = trigger.targetVolume();
        boolean sawIntermediate = false;
        for (int tick = 0; tick < 8; tick++) {
            trigger.tick(false, true, DT);
            if (trigger.active() && trigger.targetPitch() < heldPitch - 0.01f
                    && trigger.targetVolume() > 0f && trigger.targetVolume() < heldVolume) {
                sawIntermediate = true;
            }
        }
        assertTrue(sawIntermediate, "release must pass through a smooth intermediate fade");
        assertFalse(trigger.active(), "0.3s release must stop the voice");
        assertEquals(GroundRevTrigger.RELEASE_PITCH, trigger.targetPitch(), 1.0E-3f);
        assertEquals(0f, trigger.targetVolume(), 1.0E-4f);
    }

    @Test
    void cooldownBlocksImmediateRetriggerButAllowsAFreshPress() {
        GroundRevTrigger trigger = new GroundRevTrigger();
        trigger.setCooldownTicks(24);
        trigger.tick(true, true, DT);
        for (int tick = 0; tick < 60; tick++) {
            trigger.tick(true, true, DT);
        }
        for (int tick = 0; tick < 8; tick++) {
            trigger.tick(false, true, DT);
        }
        assertFalse(trigger.active());
        trigger.tick(true, true, DT);
        assertFalse(trigger.active(), "cooldown must block an immediate retrigger");
        for (int tick = 0; tick < 24; tick++) {
            trigger.tick(false, true, DT);
        }
        trigger.tick(true, true, DT);
        assertTrue(trigger.active(), "a fresh press after cooldown must start again");
    }

    @Test
    void unconfiguredOrJeepPackStaysSilent() {
        GroundRevTrigger trigger = new GroundRevTrigger();
        for (int tick = 0; tick < 40; tick++) {
            trigger.tick(true, false, DT);
        }
        assertFalse(trigger.active());
        assertEquals(0f, trigger.targetVolume(), 1.0E-4f);
        assertFalse(trigger.justStarted());
    }

    @Test
    void resetClearsEveryRuntimeValue() {
        GroundRevTrigger trigger = new GroundRevTrigger();
        for (int tick = 0; tick < 20; tick++) {
            trigger.tick(true, true, DT);
        }
        trigger.reset();
        assertFalse(trigger.active());
        assertEquals(0f, trigger.targetVolume(), 1.0E-4f);
        assertEquals(0f, trigger.holdSeconds(), 1.0E-4f);
    }
}
