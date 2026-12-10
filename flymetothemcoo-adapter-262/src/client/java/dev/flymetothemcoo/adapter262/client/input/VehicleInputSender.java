package dev.flymetothemcoo.adapter262.client.input;

import dev.flymetothemcoo.adapter262.DevHooks;
import dev.flymetothemcoo.adapter262.VehicleNetworking;
import dev.flymetothemcoo.adapter262.client.camera.MouseFlight;
import dev.flymetothemcoo.adapter262.client.net.ClientHandshake;
import dev.flymetothemcoo.adapter262.client.net.T5TrafficProbe;
import dev.flymetothemcoo.adapter262.client.state.ClientProxyStateRegistry;
import dev.flymetothemcoo.core.ProxyTags;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Options;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.entity.Entity;

/**
 * Sends one control sample per client tick (20 Hz) while riding an owned proxy, blending
 * manual keyboard axes with {@link MouseFlight} steering. The server rejects stale sequence
 * numbers and non-owner senders; the client never sends a position.
 */
public final class VehicleInputSender {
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

        Options options = minecraft.options;
        boolean autoDrive = DevHooks.flag("flymetothemcoo.autodrive");
        float manualSteer = autoDrive ? 0f : axis(options.keyLeft, options.keyRight);
        float manualPitch = autoDrive ? 0f : axis(options.keyUp, options.keyDown);
        float throttle = autoDrive ? 1f : axis(options.keyJump, options.keySprint);
        boolean brake = !autoDrive && options.keySprint.isDown();

        float steer = autoDrive ? 0f : MouseFlight.yawInput(vehicle, manualSteer);
        float pitch = autoDrive ? 0f : MouseFlight.pitchInput(vehicle, manualPitch);

        if (!ClientHandshake.isOperational()
                || !ClientPlayNetworking.canSend(VehicleNetworking.ControlPayload.TYPE)) {
            return;
        }
        ClientPlayNetworking.send(new VehicleNetworking.ControlPayload(sequence++, throttle, steer,
                pitch, brake));
        T5TrafficProbe.onInputSent();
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

    private static boolean isProxy(Entity entity) {
        return ClientProxyStateRegistry.isManagedProxy(entity)
                || (entity.getCustomName() != null && ProxyTags.PROXY.equals(entity.getCustomName().getString()));
    }
}
