package dev.flymetothemcoo.adapter262.client.hud;

import dev.flymetothemcoo.adapter262.VehicleNetworking;
import dev.flymetothemcoo.adapter262.client.config.ClientSettings;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.sounds.SoundEvents;

/**
 * Client-side HUD snapshot. Only the latest server payload is rendered; stale values disappear
 * after a short timeout so a disconnect does not leave a frozen HUD on screen.
 */
public final class VehicleHudState {
    public enum Corner {
        TOP_LEFT,
        TOP_RIGHT,
        BOTTOM_LEFT,
        BOTTOM_RIGHT,
        OFF
    }

    private static final long STALE_MILLIS = 2500L;

    private static volatile VehicleNetworking.HudPayload payload;
    private static volatile long updatedAt;
    private static volatile Corner corner = Corner.BOTTOM_RIGHT;

    private VehicleHudState() {
    }

    public static void accept(VehicleNetworking.HudPayload next) {
        VehicleNetworking.HudPayload previous = payload;
        payload = next;
        updatedAt = System.currentTimeMillis();
        if (!ClientSettings.get().alertSoundEnabled()) {
            return;
        }
        boolean fuelEdge = next.lowFuelAlert()
                && (previous == null || !previous.lowFuelAlert());
        boolean healthEdge = next.lowHealthAlert()
                && (previous == null || !previous.lowHealthAlert());
        if (!fuelEdge && !healthEdge) {
            return;
        }
        LocalPlayer player = Minecraft.getInstance().player;
        if (player != null) {
            player.playSound(SoundEvents.NOTE_BLOCK_PLING.value(), 0.6f,
                    fuelEdge ? 1.8f : 0.9f);
        }
    }

    public static VehicleNetworking.HudPayload payload() {
        if (payload == null || System.currentTimeMillis() - updatedAt > STALE_MILLIS) {
            return null;
        }
        return payload;
    }

    public static Corner corner() {
        return corner;
    }

    public static void setCorner(Corner next) {
        corner = next;
    }
}