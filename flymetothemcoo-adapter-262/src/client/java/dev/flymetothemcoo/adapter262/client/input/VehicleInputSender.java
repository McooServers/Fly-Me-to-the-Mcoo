package dev.flymetothemcoo.adapter262.client.input;

import dev.flymetothemcoo.adapter262.DevHooks;
import dev.flymetothemcoo.adapter262.VehicleNetworking;
import dev.flymetothemcoo.adapter262.VehicleNetworking.HudPayload;
import dev.flymetothemcoo.adapter262.VehicleNetworking.ProxyConfigPayload;
import dev.flymetothemcoo.adapter262.client.camera.MouseFlight;
import dev.flymetothemcoo.adapter262.client.compat.McooFlightSimCompat;
import dev.flymetothemcoo.adapter262.client.hud.VehicleHudState;
import dev.flymetothemcoo.adapter262.client.net.ClientHandshake;
import dev.flymetothemcoo.adapter262.client.net.T5TrafficProbe;
import dev.flymetothemcoo.adapter262.client.state.ClientProxyStateRegistry;
import dev.flymetothemcoo.adapter262.client.state.ClientProxyStateRegistry.ClientProxyState;
import dev.flymetothemcoo.api.FlightSimContext;
import dev.flymetothemcoo.api.VehicleInputSink;
import dev.flymetothemcoo.core.ProxyTags;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;

/**
 * Sends one control sample per client tick (20 Hz) while riding an owned proxy, blending
 * manual keyboard axes with {@link MouseFlight} steering. When the owner enabled the per-instance
 * flight-simulator toggle and the external Mcoo-Flight-Simulator mod is installed, a registered
 * provider may generate the axes instead; the platform still clamps and rate-limits them and the
 * server remains authoritative. The client never sends a position.
 */
public final class VehicleInputSender {
    private static final SampleSink SAMPLE_SINK = new SampleSink();
    private static int sequence;

    private VehicleInputSender() {
    }

    public static void tick(Minecraft minecraft) {
        LocalPlayer player = minecraft.player;
        if (player == null) {
            return;
        }
        Entity vehicle = player.getVehicle();
        if (vehicle == null || !isProxy(vehicle)) {
            return;
        }
        if (!ClientHandshake.isOperational()
                || !ClientPlayNetworking.canSend(VehicleNetworking.ControlPayload.TYPE)) {
            return;
        }

        boolean autoDrive = DevHooks.flag("flymetothemcoo.autodrive");
        // Use the FlyMe rebindable mappings (defaults coincide with vanilla WASD) so the garage
        // key-binding editor and vanilla Controls edit the same KeyMapping objects.
        float manualSteer = autoDrive ? 0f : axis(VehicleKeyBindings.STEER_LEFT_KEY,
                VehicleKeyBindings.STEER_RIGHT_KEY);
        float manualPitch = autoDrive ? 0f : axis(VehicleKeyBindings.PITCH_DOWN_KEY,
                VehicleKeyBindings.PITCH_UP_KEY);
        float throttle = autoDrive ? 1f : axis(VehicleKeyBindings.THROTTLE_UP_KEY,
                VehicleKeyBindings.THROTTLE_DOWN_KEY);
        boolean brake = !autoDrive && VehicleKeyBindings.THROTTLE_DOWN_KEY.isDown();

        float steer = autoDrive ? 0f : MouseFlight.yawInput(vehicle, manualSteer);
        float pitch = autoDrive ? 0f : MouseFlight.pitchInput(vehicle, manualPitch);

        if (!autoDrive) {
            ClientProxyState proxyState = ClientProxyStateRegistry.get(vehicle);
            ProxyConfigPayload config = proxyState == null ? null : proxyState.config;
            if (config != null && McooFlightSimCompat.isActive(McooFlightSimCompat.isAvailable(),
                    config.airplane(), config.flightSimulatorSupported(),
                    config.flightSimulatorToggle())) {
                FlightSimContext context = buildContext(minecraft, vehicle, config, proxyState);
                SAMPLE_SINK.reset();
                if (McooFlightSimCompat.sampleIfActive(context, SAMPLE_SINK)) {
                    throttle = SAMPLE_SINK.throttle;
                    steer = SAMPLE_SINK.steer;
                    pitch = SAMPLE_SINK.pitch;
                    brake = SAMPLE_SINK.brake;
                }
            }
        }

        ClientPlayNetworking.send(new VehicleNetworking.ControlPayload(sequence++,
                Mth.clamp(throttle, -1f, 1f), Mth.clamp(steer, -1f, 1f),
                Mth.clamp(pitch, -1f, 1f), brake));
        T5TrafficProbe.onInputSent();
    }

    private static FlightSimContext buildContext(Minecraft minecraft, Entity vehicle,
                                                 ProxyConfigPayload config, ClientProxyState state) {
        HudPayload hud = VehicleHudState.payload();
        float fuel = hud == null ? 0f : hud.fuel();
        float maxFuel = hud == null ? 0f : hud.maxFuel();
        float health = hud == null ? 0f : hud.health();
        float maxHealth = hud == null ? 0f : hud.maxHealth();
        double velocityX = state != null && state.hasTelemetry
                ? state.vx : vehicle.getDeltaMovement().x;
        double velocityY = state != null && state.hasTelemetry
                ? state.vy : vehicle.getDeltaMovement().y;
        double velocityZ = state != null && state.hasTelemetry
                ? state.vz : vehicle.getDeltaMovement().z;
        float yaw = state != null && state.hasTelemetry ? state.yaw : vehicle.getYRot();
        float pitch = state != null && state.hasTelemetry ? state.pitch : vehicle.getXRot();
        float roll = state != null && state.hasTelemetry ? state.roll : 0f;
        boolean onGround = state != null ? state.onGround : vehicle.onGround();
        float partialTick = minecraft.getDeltaTracker().getGameTimeDeltaPartialTick(true);
        return new FlightSimContext(config.definitionId(), config.instanceId(),
                vehicle.getX(), vehicle.getY(), vehicle.getZ(), velocityX, velocityY, velocityZ,
                yaw, pitch, roll, fuel, maxFuel, health, maxHealth, onGround, partialTick,
                MouseFlight.isEnabledFor(vehicle));
    }

    private static float axis(KeyMapping positive, KeyMapping negative) {
        float value = 0f;
        if (positive.isDown()) {
            value += 1f;
        }
        if (negative.isDown()) {
            value -= 1f;
        }
        return value;
    }

    /** Managed by the server registry, or still carrying the proxy marker before config arrives. */
    public static boolean isProxy(Entity entity) {
        return ClientProxyStateRegistry.isManagedProxy(entity)
                || (entity.getCustomName() != null && ProxyTags.PROXY.equals(entity.getCustomName().getString()));
    }

    /** Reused per-tick accumulator; avoids allocations in the 20 Hz client input path. */
    private static final class SampleSink implements VehicleInputSink {
        private float throttle;
        private float steer;
        private float pitch;
        private boolean brake;

        void reset() {
            throttle = 0f;
            steer = 0f;
            pitch = 0f;
            brake = false;
        }

        @Override
        public void set(float throttle, float steer, float pitch, boolean brake) {
            this.throttle = throttle;
            this.steer = steer;
            this.pitch = pitch;
            this.brake = brake;
        }
    }
}