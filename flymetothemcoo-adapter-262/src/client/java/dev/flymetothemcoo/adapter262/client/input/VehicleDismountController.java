package dev.flymetothemcoo.adapter262.client.input;

import dev.flymetothemcoo.adapter262.VehicleNetworking;
import dev.flymetothemcoo.adapter262.client.state.ClientProxyStateRegistry;
import dev.flymetothemcoo.adapter262.client.state.ClientProxyStateRegistry.ClientProxyState;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.Entity;

/**
 * Dedicated dismount key. Vanilla Shift-dismount is blocked for managed proxies, so on-ground a
 * single press leaves immediately and airborne requires a second press within 20 ticks.
 */
public final class VehicleDismountController {
    private static final int AIR_CONFIRM_TICKS = 20;
    private static final int STOPPED_HINT_TICKS = 30;
    private static final int HINT_COOLDOWN_TICKS = 100;
    private static final double STOPPED_SPEED_SQ = 0.0025;

    private static int sequence;
    private static int lastAirPressTick = -1_000;
    private static int stoppedTicks;
    private static int hintCooldown;

    private VehicleDismountController() {
    }

    public static void tick(Minecraft client) {
        LocalPlayer player = client.player;
        if (player == null) {
            lastAirPressTick = -1_000;
            stoppedTicks = 0;
            return;
        }
        Entity root = player.getRootVehicle();
        boolean managed = ClientProxyStateRegistry.isManagedProxy(root);
        if (hintCooldown > 0) {
            hintCooldown--;
        }
        ClientProxyState state = managed ? ClientProxyStateRegistry.get(root) : null;

        while (VehicleKeyBindings.DISMOUNT_KEY.consumeClick()) {
            if (!managed || client.gui.screen() != null) {
                continue;
            }
            if (!ClientPlayNetworking.canSend(VehicleNetworking.DismountPayload.TYPE)) {
                continue;
            }
            boolean airborne = state == null ? !root.onGround() : !state.onGround;
            int now = player.tickCount;
            if (airborne && now - lastAirPressTick > AIR_CONFIRM_TICKS) {
                lastAirPressTick = now;
                player.sendOverlayMessage(Component.translatable(
                        "flymetothemcoo.hint.dismount_air",
                        VehicleKeyBindings.DISMOUNT_KEY.getTranslatedKeyMessage()));
            } else {
                lastAirPressTick = -1_000;
                sendDismount();
            }
        }

        if (managed && state != null && state.onGround && client.gui.screen() == null
                && VehicleKeyBindings.THROTTLE_DOWN_KEY.isDown()) {
            double vx = state.vx;
            double vy = state.vy;
            double vz = state.vz;
            if (vx * vx + vy * vy + vz * vz < STOPPED_SPEED_SQ) {
                stoppedTicks++;
                if (stoppedTicks >= STOPPED_HINT_TICKS && hintCooldown <= 0) {
                    hintCooldown = HINT_COOLDOWN_TICKS;
                    stoppedTicks = 0;
                    player.sendOverlayMessage(Component.translatable(
                            "flymetothemcoo.hint.dismount_ground",
                            VehicleKeyBindings.DISMOUNT_KEY.getTranslatedKeyMessage()));
                }
            } else {
                stoppedTicks = 0;
            }
        } else {
            stoppedTicks = 0;
        }
    }

    private static void sendDismount() {
        if (ClientPlayNetworking.canSend(VehicleNetworking.DismountPayload.TYPE)) {
            ClientPlayNetworking.send(new VehicleNetworking.DismountPayload(sequence++));
        }
    }
}