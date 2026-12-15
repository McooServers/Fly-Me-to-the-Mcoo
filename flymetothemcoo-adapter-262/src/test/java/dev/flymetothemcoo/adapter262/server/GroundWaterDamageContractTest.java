package dev.flymetothemcoo.adapter262.server;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.flymetothemcoo.core.InstanceState;
import dev.flymetothemcoo.core.VehicleInput;
import dev.flymetothemcoo.core.VehicleInstance;
import dev.flymetothemcoo.core.ia.VehicleProperties;
import dev.flymetothemcoo.core.physics.GroundPhysicsConfig;
import dev.flymetothemcoo.core.physics.GroundPhysicsSolver;
import dev.flymetothemcoo.core.physics.GroundProfile;
import dev.flymetothemcoo.core.physics.GroundTerrainSample;
import dev.flymetothemcoo.core.physics.GroundWaterProbe;
import dev.flymetothemcoo.core.physics.VehiclePhysicsInput;
import java.util.UUID;
import org.junit.jupiter.api.Test;

/**
 * P6-13 batch 18: server contract for "a GROUND vehicle entering water is damaged immediately".
 *
 * <p>{@code VehicleRuntime} owns the Minecraft-side detection and state switch; these tests pin
 * the pure rules it depends on: only a live ground vehicle triggers, a zero-health wreck has no
 * drivetrain at all, and mere water drag never damages the hull by itself.</p>
 */
class GroundWaterDamageContractTest {
    private static final double GROUND_Y = 64.0;

    @Test
    void onlyALiveGroundVehicleTriggersWaterDamage() {
        assertTrue(GroundWaterProbe.shouldDamage(true, 100f, true));
        assertFalse(GroundWaterProbe.shouldDamage(false, 100f, true),
                "AIR vehicles keep their original buoyancy and must not be zeroed");
        assertFalse(GroundWaterProbe.shouldDamage(true, 0f, true),
                "an already damaged vehicle must not re-fire the log/prompt");
        assertFalse(GroundWaterProbe.shouldDamage(true, 100f, false),
                "dry land (and rain, which is not a water block) must never trigger");
        assertEquals(InstanceState.ACTIVE_DISABLED, VehicleRuntime.waterDamageState(),
                "a flooded vehicle is persisted as ACTIVE_DISABLED, never deleted");
    }

    @Test
    void aFloodedGroundVehicleLosesItsDrivetrainPermanently() {
        GroundPhysicsConfig config = GroundPhysicsConfig.defaultsFor(GroundProfile.STREET);
        GroundPhysicsSolver solver = new GroundPhysicsSolver(config, new VehicleProperties(null),
                100f, 0f, false, 100f, 1f, 4096.0, 0.0, GROUND_Y, 0.0, 0f, 0f, 100f, 100f);
        // This is the exact authoritative effect of VehicleRuntime.applyWaterDamage.
        solver.setHealth(0f);
        for (int tick = 0; tick < 100; tick++) {
            solver.step(input(1f, 0f, false, false, true));
        }
        assertFalse(solver.isPowered(), "a wreck must stay unpowered");
        assertEquals(0.0, solver.speedMetersPerSecond(), 1.0E-9,
                "holding throttle must never move a flooded vehicle");
        assertEquals(0f, solver.engineTarget(), 1.0E-6f);
    }

    @Test
    void waterDragAloneNeverDamagesTheHull() {
        GroundPhysicsConfig config = GroundPhysicsConfig.defaultsFor(GroundProfile.STREET);
        GroundPhysicsSolver solver = new GroundPhysicsSolver(config, new VehicleProperties(null),
                100f, 0f, false, 100f, 1f, 4096.0, 0.0, GROUND_Y, 0.0, 0f, 0f, 100f, 100f);
        for (int tick = 0; tick < 120; tick++) {
            solver.step(input(1f, 0f, false, false, true));
        }
        assertEquals(100f, solver.health(), 1.0E-4f,
                "the solver only applies drag; the runtime owns the one-shot water damage");
    }

    @Test
    void airVehiclesKeepTheirOwnWaterBehaviour() {
        // The trigger is gated on GROUND; this asserts the gate the AIR runtime never enters.
        assertFalse(GroundWaterProbe.shouldDamage(false, 75f, true));
    }

    /**
     * P6-13 review: repairing a flooded instance (GUI repair or {@code /fmtm restore}) must clear
     * the {@code ACTIVE_DISABLED} state once health is positive again, while a STORED instance is
     * never auto-summoned by a health write.
     */
    @Test
    void repairingAFloodedInstanceRestoresItsActiveState() {
        VehicleInstance instance = VehicleInstance.create("flymetothemcoo:bamboo_hopper",
                UUID.randomUUID(), 100f, 100f, "minecraft:overworld", 0.0, 64.0, 0.0);
        instance.setState(InstanceState.ACTIVE);
        instance.setHealth(0f);
        instance.setState(InstanceState.ACTIVE_DISABLED);
        instance.setHealth(50f);
        assertEquals(InstanceState.ACTIVE, instance.state(),
                "repair or /fmtm restore above zero must clear ACTIVE_DISABLED");

        instance.setState(InstanceState.STORED);
        instance.setHealth(100f);
        assertEquals(InstanceState.STORED, instance.state(),
                "a STORED instance must never be auto-summoned by a health write");
    }

    private static VehiclePhysicsInput input(float throttle, float steer, boolean brake,
                                             boolean handbrake, boolean inWater) {
        GroundTerrainSample sample = GroundTerrainSample.fourWheel(0.6f,
                (float) GROUND_Y, (float) GROUND_Y, (float) GROUND_Y, (float) GROUND_Y, inWater);
        return new VehiclePhysicsInput(new VehicleInput(0, throttle, steer, 0f, brake, handbrake),
                true, inWater, false, GROUND_Y, false, 0f, sample);
    }
}