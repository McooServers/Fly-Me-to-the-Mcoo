package dev.flymetothemcoo.adapter262.server;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.flymetothemcoo.adapter262.store.VehicleStore;
import dev.flymetothemcoo.core.InstanceState;
import dev.flymetothemcoo.core.ResultCode;
import dev.flymetothemcoo.core.VehicleDefinition;
import dev.flymetothemcoo.core.security.VehicleRequestGate;
import dev.flymetothemcoo.core.VehicleInstance;
import dev.flymetothemcoo.core.VehicleToggle;
import dev.flymetothemcoo.core.VehicleType;
import dev.flymetothemcoo.core.actuator.ActuatorConfig;
import dev.flymetothemcoo.core.ia.AfterburnerConfig;
import dev.flymetothemcoo.core.ia.BoundingBoxDescriptor;
import dev.flymetothemcoo.core.ia.SeatCameraConfig;
import dev.flymetothemcoo.core.ia.VehicleProperties;
import dev.flymetothemcoo.core.render.RenderConfig;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;

/** Server-authoritative GUI guards that can be exercised without live players. */
class VehicleServiceTest {
    @Test
    void lookupEnforcesOwnerAndInstanceValidation() {
        VehicleStore store = new VehicleStore();
        UUID owner = UUID.randomUUID();
        VehicleInstance instance = VehicleInstance.create("example:test", owner,
                100f, 50f, "minecraft:overworld", 0, 64, 0);
        store.put(instance);

        VehicleService.InstanceLookup found =
                VehicleService.lookup(store, owner, instance.instanceId().toString());
        assertNull(found.failureCode());
        assertSame(instance, found.instance());

        assertEquals(ResultCode.NOT_OWNER,
                VehicleService.lookup(store, UUID.randomUUID(),
                        instance.instanceId().toString()).failureCode());
        assertEquals(ResultCode.UNKNOWN_INSTANCE,
                VehicleService.lookup(store, owner, UUID.randomUUID().toString()).failureCode());
        assertEquals(ResultCode.UNKNOWN_INSTANCE,
                VehicleService.lookup(store, owner, "not-a-uuid").failureCode());
        assertEquals(ResultCode.UNKNOWN_INSTANCE,
                VehicleService.lookup(store, owner, null).failureCode());
        assertEquals(ResultCode.INVALID_REQUEST,
                VehicleService.lookup(null, owner, instance.instanceId().toString()).failureCode());
    }

    @Test
    void unsupportedActionsAreRejectedBeforeDispatch() {
        assertTrue(VehicleService.isSupportedAction(0));
        assertTrue(VehicleService.isSupportedAction(9));
        assertFalse(VehicleService.isSupportedAction(-1));
        assertFalse(VehicleService.isSupportedAction(10));
        assertFalse(VehicleService.isSupportedAction(Integer.MAX_VALUE));
    }

    @Test
    void summonPrecheckReportsStateDefinitionDimensionAndAirborne() {
        VehicleDefinition air = definition(VehicleType.AIR, AfterburnerConfig.DISABLED);
        VehicleInstance stored = instance(InstanceState.STORED);
        VehicleInstance active = instance(InstanceState.ACTIVE);

        assertEquals(ResultCode.OK,
                VehicleService.summonPrecheck(stored, air, true, "minecraft:overworld"));
        assertEquals(ResultCode.ALREADY_ACTIVE,
                VehicleService.summonPrecheck(active, air, true, "minecraft:overworld"));
        assertEquals(ResultCode.UNKNOWN_DEFINITION,
                VehicleService.summonPrecheck(stored, null, true, "minecraft:overworld"));
        assertEquals(ResultCode.DIMENSION_NOT_ALLOWED,
                VehicleService.summonPrecheck(stored, air, true, "minecraft:the_nether"));
        assertEquals(ResultCode.AIRBORNE,
                VehicleService.summonPrecheck(stored, air, false, "minecraft:overworld"));
        assertEquals(ResultCode.DIMENSION_NOT_ALLOWED,
                VehicleService.summonPrecheck(stored, air, false, ""));
    }

    @Test
    void favoriteTogglePersistsOnTheStore() {
        VehicleStore store = new VehicleStore();
        UUID player = UUID.randomUUID();
        VehicleDefinition definition = definition(VehicleType.AIR, AfterburnerConfig.DISABLED);

        assertEquals(ResultCode.OK, VehicleService.setFavorite(store, player, definition, true));
        assertTrue(store.profile(player).isFavorite(definition.id()));
        assertEquals(ResultCode.OK, VehicleService.setFavorite(store, player, definition, false));
        assertFalse(store.profile(player).isFavorite(definition.id()));
        assertEquals(ResultCode.UNKNOWN_DEFINITION,
                VehicleService.setFavorite(store, player, null, true));
        assertEquals(ResultCode.UNKNOWN_DEFINITION,
                VehicleService.setFavorite(null, player, definition, true));
    }

    @Test
    void togglePermissionsFollowDefinitionCapabilities() {
        VehicleDefinition airAfterburner = definition(VehicleType.AIR,
                new AfterburnerConfig(true, 1.5f, 2.0f, 0.0f));
        VehicleDefinition airNoAfterburner = definition(VehicleType.AIR, AfterburnerConfig.DISABLED);
        VehicleDefinition groundAfterburner = definition(VehicleType.GROUND,
                new AfterburnerConfig(true, 1.5f, 2.0f, 0.0f));

        assertTrue(VehicleService.isToggleAllowed(airAfterburner, VehicleToggle.AFTERBURNER));
        assertFalse(VehicleService.isToggleAllowed(airNoAfterburner, VehicleToggle.AFTERBURNER));
        assertTrue(VehicleService.isToggleAllowed(airAfterburner, VehicleToggle.FLIGHT_SIMULATOR));
        assertFalse(VehicleService.isToggleAllowed(groundAfterburner, VehicleToggle.FLIGHT_SIMULATOR));
        assertTrue(VehicleService.isToggleAllowed(groundAfterburner, VehicleToggle.LOW_FUEL_ALERT));
        assertTrue(VehicleService.isToggleAllowed(groundAfterburner, VehicleToggle.LOW_HEALTH_ALERT));
    }

    @Test
    void guiGateRejectsReplayedRequestIds() {
        VehicleRequestGate gate = VehicleService.requestGate();
        UUID player = UUID.randomUUID();
        try {
            assertEquals(ResultCode.OK, gate.checkGuiRequest(player, "same-id"));
            assertEquals(ResultCode.REPLAY_REJECTED, gate.checkGuiRequest(player, "same-id"));
            assertEquals(ResultCode.OK, gate.checkGuiRequest(player, "fresh-id"));
        } finally {
            gate.onDisconnect(player);
        }
    }

    @Test
    void guiGateRateLimitsTheNinthBurstRequest() {
        VehicleRequestGate gate = VehicleService.requestGate();
        UUID player = UUID.randomUUID();
        try {
            for (int i = 0; i < VehicleRequestGate.GUI_BURST; i++) {
                assertEquals(ResultCode.OK, gate.checkGuiRequest(player, "burst-" + i));
            }
            assertEquals(ResultCode.RATE_LIMITED,
                    gate.checkGuiRequest(player, "burst-overflow"));
        } finally {
            gate.onDisconnect(player);
        }
    }

    private static VehicleInstance instance(InstanceState state) {
        VehicleInstance instance = VehicleInstance.create("example:test", UUID.randomUUID(),
                100f, 50f, "minecraft:overworld", 0, 64, 0);
        instance.setState(state);
        return instance;
    }

    private static VehicleDefinition definition(VehicleType type, AfterburnerConfig afterburner) {
        boolean air = type == VehicleType.AIR;
        return new VehicleDefinition("example:test", type, "Test", "", "",
                new VehicleProperties(Map.of()), false, 100f, 1f, 0,
                List.of(), List.of(), 100f, 1f, 256.0, 1, 10,
                air ? "minecraft:happy_ghast" : "minecraft:minecart",
                air, air ? "red" : "yellow",
                BoundingBoxDescriptor.computeUnified(List.of(), 0f, 0f,
                        air ? 1.75f : 1.2f, air ? 0.85f : 0.9f),
                List.of(), air ? SeatCameraConfig.airDefault() : SeatCameraConfig.groundDefault(),
                "author", "license", List.of("vanilla_furnace_fuel"), "example", "", Map.of(),
                air ? VehicleDefinition.FLIGHT_PROFILE_AIRPLANE
                        : VehicleDefinition.FLIGHT_PROFILE_GROUND_BASIC,
                afterburner, null, null, List.of(), null, 0f, 0f,
                VehicleDefinition.DEFAULT_ALLOWED_DIMENSIONS,
                VehicleDefinition.DEFAULT_COLLISION_SAFE_SPEED,
                VehicleDefinition.DEFAULT_COLLISION_DAMAGE_SCALE, List.of(), null,
                ActuatorConfig.NONE, RenderConfig.DEFAULT, 0f);
    }
}