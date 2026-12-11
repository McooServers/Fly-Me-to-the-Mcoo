package dev.flymetothemcoo.adapter262.server;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.Test;

/**
 * Regression coverage for summon placement: looking down must never drive the candidate below the
 * player's feet (the old 3D look vector reached y-1.7 at a 60 degree pitch).
 */
class ProxyEntityControllerSpawnTest {
    @Test
    void candidateHeightsNeverDropBelowFeetWhenLookingDown45Or60() {
        double feetY = 64.0;
        List<Vec3> candidates = ProxyEntityController.summonCandidates(12.5, feetY, -3.25,
                90.0f, 1.75);
        for (Vec3 candidate : candidates) {
            assertTrue(candidate.y >= feetY + 0.05 - 1.0e-9,
                    "candidate below feet: " + candidate);
        }
        assertEquals(feetY + 0.05, ProxyEntityController.spawnPositionFor(12.5, feetY, -3.25,
                90.0f).y, 1.0e-9);
    }

    @Test
    void horizontalForwardDistanceUsesWidthAndKeepsSecondRing() {
        List<Vec3> candidates = ProxyEntityController.summonCandidates(0.0, 70.0, 0.0, 0.0f, 1.75);
        double firstDistance = Math.max(2.5, 1.75 * 0.5 + 0.8);
        Vec3 first = candidates.get(0);
        assertEquals(firstDistance, Math.hypot(first.x, first.z), 1.0e-9);
        Vec3 secondRing = candidates.get(3);
        assertEquals(firstDistance + 1.2, Math.hypot(secondRing.x, secondRing.z), 1.0e-9);
        Vec3 feetFallback = candidates.get(candidates.size() - 1);
        assertEquals(0.0, feetFallback.x, 1.0e-9);
        assertEquals(70.0 + 0.05, feetFallback.y, 1.0e-9);
        assertEquals(0.0, feetFallback.z, 1.0e-9);
    }

    @Test
    void oldLookVectorWouldHaveDroppedBelowFeetAtDownwardPitch() {
        // Documents the exact bug being fixed: pitch 60 still must not influence actual placement.
        Vec3 oldBuggy = new Vec3(0.0, 64.0, 0.0)
                .add(Vec3.directionFromRotation(60.0f, 0.0f).scale(2.0)).add(0.0, 1.0, 0.0);
        assertTrue(oldBuggy.y < 64.0);
        assertTrue(ProxyEntityController.spawnPositionFor(0.0, 64.0, 0.0, 0.0f).y > 64.0);
    }

    @Test
    void summonYawAlwaysMatchesTheWrappedPlayerLookDirection() {
        assertEquals(0.0f, ProxyEntityController.summonYaw(0.0f), 0.0f);
        assertEquals(90.0f, ProxyEntityController.summonYaw(90.0f), 0.0f);
        assertEquals(-90.0f, ProxyEntityController.summonYaw(-90.0f), 0.0f);
        assertEquals(-180.0f, ProxyEntityController.summonYaw(180.0f), 0.0f);
        assertEquals(90.0f, ProxyEntityController.summonYaw(450.0f), 0.0f);
        assertEquals(-90.0f, ProxyEntityController.summonYaw(270.0f), 0.0f);
        assertEquals(175.0f, ProxyEntityController.summonYaw(535.0f), 0.0f);
    }
}