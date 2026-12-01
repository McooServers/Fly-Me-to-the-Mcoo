package dev.flymetothemcoo.adapter262.client.hud;

import dev.flymetothemcoo.adapter262.VehicleNetworking;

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
        payload = next;
        updatedAt = System.currentTimeMillis();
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