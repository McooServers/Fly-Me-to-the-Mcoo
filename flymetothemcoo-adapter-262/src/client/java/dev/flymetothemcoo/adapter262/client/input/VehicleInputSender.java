package dev.flymetothemcoo.adapter262.client.input;

import dev.flymetothemcoo.adapter262.VehicleNetworking;
import dev.flymetothemcoo.core.ProxyTags;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Options;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.entity.Entity;

/**
 * Sends one control sample per client tick (20 Hz) while riding an owned proxy. The server rejects
 * stale sequence numbers and non-owner senders; the client never sends a position.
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
        boolean autoDrive = Boolean.getBoolean("flymetothemcoo.autodrive");
        float throttle = autoDrive ? 1f : axis(options.keyUp, options.keyDown);
        float steer = autoDrive ? 0f : axis(options.keyRight, options.keyLeft);
        float pitch = autoDrive ? 0f : (options.keyJump.isDown() ? 1f : 0f);
        boolean brake = !autoDrive && options.keyShift.isDown();

        if (!ClientPlayNetworking.canSend(VehicleNetworking.ControlPayload.TYPE)) {
            return;
        }
        ClientPlayNetworking.send(new VehicleNetworking.ControlPayload(sequence++, throttle, steer,
                pitch, brake));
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
        return entity.getCustomName() != null && ProxyTags.PROXY.equals(entity.getCustomName().getString());
    }
}