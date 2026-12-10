package dev.flymetothemcoo.adapter262.client.hud;

import dev.flymetothemcoo.adapter262.VehicleNetworking;
import dev.flymetothemcoo.adapter262.client.camera.MouseFlight;
import dev.flymetothemcoo.adapter262.client.config.ClientSettings;
import java.util.Locale;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElement;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;

/**
 * Lightweight speed/fuel/health HUD. Uses only vanilla HUD APIs and plain text; no HiOre widget is
 * added for HUD.
 */
public final class VehicleHud implements HudElement {
    private static final int PANEL_COLOR = 0x90000000;
    private static final int SPEED_COLOR = 0xFFFFFFFF;
    private static final int FUEL_COLOR = 0xFFFFC857;
    private static final int HEALTH_COLOR = 0xFFFF6B6B;
    private static final int MARGIN = 6;
    private static final int PADDING = 3;

    @Override
    public void extractRenderState(GuiGraphicsExtractor extractor, DeltaTracker deltaTracker) {
        MouseFlight.renderHud(extractor);
        if (!ClientSettings.get().hudEnabled()) {
            return;
        }
        VehicleHudState.Corner corner = VehicleHudState.corner();
        if (corner == VehicleHudState.Corner.OFF) {
            return;
        }
        VehicleNetworking.HudPayload payload = VehicleHudState.payload();
        if (payload == null) {
            return;
        }

        Minecraft minecraft = Minecraft.getInstance();
        Font font = minecraft.font;
        String speed = String.format(Locale.ROOT, "Speed %.1f m/s", payload.speed());
        String fuel = String.format(Locale.ROOT, "Fuel %d%%", Math.round(ratio(payload.fuel(),
                payload.maxFuel()) * 100f));
        String health = String.format(Locale.ROOT, "Health %d%%", Math.round(ratio(payload.health(),
                payload.maxHealth()) * 100f));

        int width = Math.max(font.width(speed), Math.max(font.width(fuel), font.width(health)));
        int height = font.lineHeight * 3 + 2;
        int guiWidth = extractor.guiWidth();
        int guiHeight = extractor.guiHeight();
        int x = switch (corner) {
            case TOP_LEFT, BOTTOM_LEFT -> MARGIN;
            default -> Math.max(MARGIN, guiWidth - width - MARGIN);
        };
        int y = switch (corner) {
            case TOP_LEFT, TOP_RIGHT -> MARGIN;
            default -> Math.max(MARGIN, guiHeight - height - MARGIN);
        };

        extractor.fill(x - PADDING, y - PADDING, x + width + PADDING, y + height + PADDING,
                PANEL_COLOR);
        extractor.text(font, speed, x, y, SPEED_COLOR);
        extractor.text(font, fuel, x, y + font.lineHeight, payload.powered() ? FUEL_COLOR : HEALTH_COLOR);
        extractor.text(font, health, x, y + font.lineHeight * 2, HEALTH_COLOR);
    }

    private static float ratio(float value, float max) {
        return max <= 0f ? 0f : Math.max(0f, Math.min(1f, value / max));
    }
}