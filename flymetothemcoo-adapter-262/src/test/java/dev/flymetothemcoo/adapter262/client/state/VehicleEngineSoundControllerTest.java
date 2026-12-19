package dev.flymetothemcoo.adapter262.client.state;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.flymetothemcoo.adapter262.VehicleNetworking.ActuatorSync;
import dev.flymetothemcoo.adapter262.VehicleNetworking.ProxyConfigPayload;
import dev.flymetothemcoo.adapter262.VehicleNetworking.RenderSync;
import dev.flymetothemcoo.core.ia.GroundEngineSoundState;
import dev.flymetothemcoo.core.ia.GroundRevTrigger;
import dev.flymetothemcoo.core.ia.LoopSoundProfile;
import dev.flymetothemcoo.core.ia.RpmBand;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

/**
 * N-09 regression suite for the 674-line engine-audio controller. Covers the pure selection and
 * state-machine layers only; no OpenAL or SoundManager is touched here.
 */
class VehicleEngineSoundControllerTest {
    private static final float EPSILON = 1.0E-4f;

    @Test
    void layerSelectionPrefersInteriorThenDistanceSpecificBands() {
        LoopSoundProfile profile = profile(band("eng.ext", "eng.int", "eng.dis", "eng.far"), 24f, 64f);
        RpmBand band = profile.bands().get(0);
        assertEquals("eng.int", VehicleEngineSoundController.selectLayerKey(profile, band, true, 0));
        assertEquals("eng.ext", VehicleEngineSoundController.selectLayerKey(profile, band, false, 10));
        assertEquals("eng.dis", VehicleEngineSoundController.selectLayerKey(profile, band, false, 30));
        assertEquals("eng.far", VehicleEngineSoundController.selectLayerKey(profile, band, false, 70));

        RpmBand exteriorOnly = band("eng.ext", "", "", "");
        assertEquals("eng.ext", VehicleEngineSoundController.selectLayerKey(profile, exteriorOnly, true, 0));
        assertEquals("eng.ext", VehicleEngineSoundController.selectLayerKey(profile, exteriorOnly, false, 30));
        assertEquals("eng.ext", VehicleEngineSoundController.selectLayerKey(profile, exteriorOnly, false, 70));
    }

    @Test
    void candidateMergeKeepsStrongestDuplicateAndEvictsTheWeakestLayer() {
        VehicleEngineSoundController.LoopEngineSession session =
                new VehicleEngineSoundController.LoopEngineSession();
        session.clearCandidates();
        session.addCandidate("a", 0.2f, 0.2f, 1.0f);
        session.addCandidate("b", 0.5f, 0.5f, 1.1f);
        session.addCandidate("a", 0.8f, 0.8f, 1.2f);
        assertEquals(2, session.candidateCount());
        assertEquals("a", session.candidateKey(0));
        assertEquals(0.8f, session.candidateWeight(0), EPSILON);
        assertEquals(0.8f, session.candidateVolume(0), EPSILON);
        assertEquals(1.2f, session.candidatePitch(0), EPSILON);

        session.addCandidate("c", 0.3f, 0.3f, 1.0f);
        session.addCandidate("d", 0.4f, 0.4f, 1.0f);
        session.addCandidate("e", 0.1f, 0.1f, 1.0f);
        assertEquals(4, session.candidateCount());
        session.addCandidate("f", 0.9f, 0.9f, 1.0f);
        assertEquals(4, session.candidateCount());
        assertFalse(contains(session, "c"), "the weakest candidate must be evicted");
        assertTrue(contains(session, "f"));
    }

    @Test
    void revRequestGateAndGainMathStayFiniteAndMultiplicative() {
        assertFalse(VehicleEngineSoundController.revRequested(false, true, true, true));
        assertTrue(VehicleEngineSoundController.revRequested(true, true, false, false));
        assertTrue(VehicleEngineSoundController.revRequested(true, false, true, false));
        assertTrue(VehicleEngineSoundController.revRequested(true, false, false, true));
        assertFalse(VehicleEngineSoundController.revRequested(true, false, false, false));
        assertEquals(0.24f, VehicleEngineSoundController.revTargetVolume(0.8f, 0.5f, 0.6f),
                EPSILON);
        assertEquals(1.17f, VehicleEngineSoundController.revTargetPitch(1.1f, 1.0636364f),
                EPSILON);
    }

    @Test
    void revStateMachineCompletesMinimumPullFadesIn300msAndBreathesAtRedline() {
        GroundRevTrigger trigger = new GroundRevTrigger();
        float dt = 0.05f;
        for (int tick = 0; tick < 70; tick++) {
            trigger.tick(true, true, dt);
        }
        assertTrue(trigger.active());
        assertTrue(trigger.targetPitch() >= 1.25f && trigger.targetPitch() <= 1.32f,
                "3.5 s hold must sit at the redline breathing band");
        float volumeAtRedline = trigger.targetVolume();
        assertTrue(volumeAtRedline > 0.8f);

        for (int tick = 0; tick < 6; tick++) {
            trigger.tick(false, true, dt);
        }
        assertFalse(trigger.active(), "0.3 s release must stop the rev voice");
        assertEquals(0f, trigger.targetVolume(), EPSILON);
        assertEquals(GroundRevTrigger.RELEASE_PITCH, trigger.targetPitch(), 1.0E-3f);
    }

    @Test
    void groundEngineLatchColdStartsOnceAndShutsDownAfterThreeSeconds() {
        GroundEngineSoundState state = new GroundEngineSoundState();
        assertTrue(state.tick(true, true, true, 0f), "first throttle press cold-starts");
        assertFalse(state.tick(true, true, false, 0f), "idle grace keeps running without replay");
        for (int tick = 0; tick < GroundEngineSoundState.IDLE_SHUTDOWN_TICKS; tick++) {
            state.tick(true, true, false, 0f);
        }
        assertFalse(state.running(), "stationary idle must shut the engine off after 3 s");
        assertTrue(state.tick(true, true, true, 0f), "a new press after shutdown cold-starts");
        assertFalse(state.tick(false, true, true, 0f), "driver leaving stops the latch");
        assertFalse(state.running());
    }

    @Test
    void stopEntityOnUnknownProxyIsSafeAndLeavesNoLayers() {
        VehicleEngineSoundController.stopEntity(404);
        assertEquals(0, VehicleEngineSoundController.activeLoopLayerCount());
    }

    @Test
    void loopProfileAvailabilityRequiresDownloadedHashesAndBands() {
        LoopSoundProfile profile = profile(band("eng.ext", "", "", ""), 24f, 64f);
        ProxyConfigPayload missing = config(profile, Map.of());
        assertFalse(VehicleEngineSoundController.canUseLoopProfile(missing, profile));
        assertFalse(VehicleEngineSoundController.loopProfileReady(null));
        assertFalse(VehicleEngineSoundController.canUseLoopProfile(missing, LoopSoundProfile.NONE));
    }

    private static boolean contains(VehicleEngineSoundController.LoopEngineSession session,
                                    String key) {
        for (int i = 0; i < session.candidateCount(); i++) {
            if (key.equals(session.candidateKey(i))) {
                return true;
            }
        }
        return false;
    }

    private static RpmBand band(String exterior, String interior, String distant, String far) {
        return new RpmBand(exterior, interior, distant, far, 0.5f, 0.5f, 1f, 1f, 1f);
    }

    private static LoopSoundProfile profile(RpmBand band, float distantStart,
                                            float farDistantStart) {
        return new LoopSoundProfile("eng.start", "eng.stop", "eng.sputter", "eng.crank",
                "eng.crank_inside", List.of(band), distantStart, farDistantStart, 140f,
                1f, 1f, "eng.rev", 1f, 24);
    }

    private static ProxyConfigPayload config(LoopSoundProfile profile,
                                             Map<String, String> sounds) {
        return new ProxyConfigPayload(7, "pack:test", "model.bbmodel", 1.1f, 1.4f,
                0f, 0.5f, 0f, 0f, 0f, 0f, 5f, 90f, 60f, 1f, 64f, 1f, 0f, 0f, false,
                1f, 0f, true, "00000000-0000-0000-0000-000000000007", false, false,
                List.of(), "", "", 0.5f, 1f, ActuatorSync.NONE, RenderSync.DEFAULT, profile,
                sounds);
    }
}
