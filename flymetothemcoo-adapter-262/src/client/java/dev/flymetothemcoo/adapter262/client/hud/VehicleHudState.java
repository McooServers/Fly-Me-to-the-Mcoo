package dev.flymetothemcoo.adapter262.client.hud;

import dev.flymetothemcoo.adapter262.VehicleNetworking;
import dev.flymetothemcoo.adapter262.client.config.ClientSettings;
import java.util.UUID;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.sounds.SoundEvent;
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

    /**
     * Distinct vanilla note-block cues for the two edge alerts. Both are unregistered vanilla
     * events, so no client registry content is added. The bell is brighter and the lower-pitched
     * pling is clearly different, which keeps the two warnings distinguishable when they stack.
     *
     * <p>The enum carries only the vanilla sound id and mix values so the mapping stays readable
     * and unit-testable without bootstrapping the vanilla registries; {@link #event()} resolves
     * the corresponding {@code SoundEvents} constant only when the alert actually plays.</p>
     */
    public enum AlertSound {
        /** {@code SoundEvents.NOTE_BLOCK_BELL}. */
        LOW_FUEL("block.note_block.bell", 0.7f, 1.0f),
        /** {@code SoundEvents.NOTE_BLOCK_PLING}. */
        LOW_HEALTH("block.note_block.pling", 0.75f, 0.85f);

        private final String eventId;
        private final float volume;
        private final float pitch;

        AlertSound(String eventId, float volume, float pitch) {
            this.eventId = eventId;
            this.volume = volume;
            this.pitch = pitch;
        }

        public String eventId() {
            return eventId;
        }

        public float volume() {
            return volume;
        }

        public float pitch() {
            return pitch;
        }

        SoundEvent event() {
            return switch (this) {
                case LOW_FUEL -> SoundEvents.NOTE_BLOCK_BELL.value();
                case LOW_HEALTH -> SoundEvents.NOTE_BLOCK_PLING.value();
            };
        }
    }

    private static final long STALE_MILLIS = 2500L;

    private static volatile VehicleNetworking.HudPayload payload;
    private static UUID mountedProxy;
    private static volatile long updatedAt;
    private static volatile Corner corner = Corner.BOTTOM_RIGHT;

    private VehicleHudState() {
    }

    public static void accept(VehicleNetworking.HudPayload next) {
        LocalPlayer player = Minecraft.getInstance().player;
        if (player == null || player.getVehicle() == null) {
            clear();
            return;
        }
        UUID proxy = player.getVehicle().getUUID();
        VehicleNetworking.HudPayload previous = proxy.equals(mountedProxy) ? payload : null;
        mountedProxy = proxy;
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
        // Independent triggers: when both edges arrive on the same payload both cues play.
        if (fuelEdge) {
            playAlert(player, AlertSound.LOW_FUEL);
        }
        if (healthEdge) {
            playAlert(player, AlertSound.LOW_HEALTH);
        }
    }

    private static void playAlert(LocalPlayer player, AlertSound alert) {
        player.playSound(alert.event(), alert.volume(), alert.pitch());
    }

    public static VehicleNetworking.HudPayload payload() {
        if (payload == null || System.currentTimeMillis() - updatedAt > STALE_MILLIS) {
            return null;
        }
        LocalPlayer player = Minecraft.getInstance().player;
        return player != null && player.getVehicle() != null
                && player.getVehicle().getUUID().equals(mountedProxy) ? payload : null;
    }

    public static void clear() {
        payload = null;
        mountedProxy = null;
    }

    public static Corner corner() {
        return corner;
    }

    public static void setCorner(Corner next) {
        corner = next;
    }
}
