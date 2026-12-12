package dev.flymetothemcoo.adapter262.client.hud;

import dev.flymetothemcoo.adapter262.VehicleNetworking.PilotTelemetryPayload;
import dev.flymetothemcoo.api.VehicleStatus;
import dev.flymetothemcoo.core.actuator.ActuatorFlags;
import dev.flymetothemcoo.core.net.VehiclePoseBuffer;
import java.util.Arrays;
import java.util.UUID;

/** Discrete pilot samples on the pose replay clock. Never interpolate resources or switches. */
final class PilotHudSession {
    private final PilotTelemetryPayload[] history = new PilotTelemetryPayload[VehiclePoseBuffer.CAPACITY];
    private UUID instanceId;
    private int entityId;
    private int count;
    private int newest;
    private boolean hidden;

    void clear() {
        if (count > 0) {
            Arrays.fill(history, null);
        }
        count = 0;
        newest = 0;
        instanceId = null;
        hidden = false;
    }

    void bind(int entity, UUID instance) {
        if (!matches(entity, instance)) {
            clear();
            entityId = entity;
            instanceId = instance;
        }
    }

    boolean matches(int entity, UUID instance) {
        return entityId == entity && instanceId != null && instanceId.equals(instance);
    }

    void setPanelVisible(boolean visible) {
        hidden = instanceId != null && !visible;
    }

    boolean panelVisible() {
        return !hidden;
    }

    boolean accept(PilotTelemetryPayload frame) {
        if (!matches(frame.telemetry().entityId(), frame.instanceId())) {
            return false;
        }
        if (count > 0) {
            int tick = frame.telemetry().serverTick();
            int lastTick = history[newest].telemetry().serverTick();
            if (tick < lastTick) {
                return false;
            }
            if (tick == lastTick) {
                history[newest] = frame;
                return true;
            }
            newest = (newest + 1) % history.length;
        }
        history[newest] = frame;
        count = Math.min(count + 1, history.length);
        return true;
    }

    PilotTelemetryPayload sample(double time) {
        PilotTelemetryPayload selected = null;
        for (int i = 0; i < count; i++) {
            selected = history[(newest - i + history.length) % history.length];
            if (selected.telemetry().serverTick() <= time) {
                break;
            }
        }
        // Initial pose playback starts before the first sample and clamps to that sample too.
        return selected;
    }

    static VehicleStatus status(PilotTelemetryPayload frame, String definitionId,
                                float partialTick, boolean autodrive) {
        var hud = frame.hud();
        var pose = frame.telemetry();
        int flags = pose.actuatorFlags();
        return new VehicleStatus(frame.instanceId().toString(), definitionId, pose.serverTick(),
                partialTick, hud.throttle(), pose.enginePower(), hud.fuel(), hud.maxFuel(),
                hud.health(), hud.maxHealth(), hud.powered(), hud.afterburner(),
                hud.lowFuelAlert(), hud.lowHealthAlert(), ActuatorFlags.gearDeployed(flags),
                ActuatorFlags.lightsOn(flags), autodrive);
    }
}
