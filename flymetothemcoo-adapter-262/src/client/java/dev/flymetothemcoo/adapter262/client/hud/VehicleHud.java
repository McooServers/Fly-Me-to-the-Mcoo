package dev.flymetothemcoo.adapter262.client.hud;

import dev.flymetothemcoo.adapter262.VehicleNetworking;
import dev.flymetothemcoo.adapter262.client.camera.MouseFlight;
import dev.flymetothemcoo.adapter262.client.config.ClientSettings;
import java.util.List;
import java.util.Locale;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElement;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;

/**
 * Lightweight five-row speed/fuel/health/throttle/altitude HUD. Uses only vanilla HUD APIs and
 * plain text; no HiOre widget is added for HUD.
 *
 * <p>The panel is laid out as three fixed-width, left-aligned columns (label, value, unit) so the
 * unit column never shifts as digits change and the total width never jumps.</p>
 */
public final class VehicleHud implements HudElement {
    private static final int PANEL_COLOR = 0x90000000;
    private static final int SPEED_COLOR = 0xFFFFFFFF;
    private static final int FUEL_COLOR = 0xFFFFC857;
    private static final int HEALTH_COLOR = 0xFFFF6B6B;
    private static final int THROTTLE_COLOR = 0xFF4ADE80;
    private static final int ALTITUDE_COLOR = 0xFFB8BBC0;
    private static final int MARGIN = 6;
    private static final int PADDING = 3;
    private static final int ROWS = 5;
    private static final float LABEL_WIDTH = 64f;
    private static final float VALUE_WIDTH = 44f;
    private static final float UNIT_WIDTH = 28f;
    private static final float GAP = 4f;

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
        String percent = tr("hud.flymetothemcoo.unit.percent", "%");
        List<Row> rows = List.of(
                new Row(tr("hud.flymetothemcoo.speed", "Speed"),
                        String.format(Locale.ROOT, "%.1f", payload.speed()),
                        tr("hud.flymetothemcoo.unit.mps", "m/s"), SPEED_COLOR),
                new Row(tr("hud.flymetothemcoo.fuel", "Fuel"),
                        Integer.toString(percent(payload.fuel(), payload.maxFuel())),
                        percent, FUEL_COLOR),
                new Row(tr("hud.flymetothemcoo.health", "Health"),
                        Integer.toString(percent(payload.health(), payload.maxHealth())),
                        percent, HEALTH_COLOR),
                new Row(tr("hud.flymetothemcoo.throttle", "Throttle"),
                        Integer.toString(percent(payload.throttle(), 1f)), percent, THROTTLE_COLOR),
                new Row(tr("hud.flymetothemcoo.altitude", "Altitude"),
                        Long.toString(Math.round(payload.altitude())),
                        tr("hud.flymetothemcoo.unit.meters", "m"), ALTITUDE_COLOR));

        int width = Math.round(LABEL_WIDTH + GAP + VALUE_WIDTH + GAP + UNIT_WIDTH);
        int height = font.lineHeight * ROWS + 2;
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
        int labelX = x + PADDING;
        int valueX = Math.round(labelX + LABEL_WIDTH + GAP);
        int unitX = Math.round(labelX + LABEL_WIDTH + GAP + VALUE_WIDTH + GAP);
        for (int i = 0; i < rows.size(); i++) {
            Row row = rows.get(i);
            int rowY = y + PADDING + i * font.lineHeight;
            extractor.text(font, row.label(), labelX, rowY, row.color());
            extractor.text(font, row.value(), valueX, rowY, row.color());
            extractor.text(font, row.unit(), unitX, rowY, row.color());
        }
    }

    private static int percent(float value, float max) {
        return Math.round(ratio(value, max) * 100f);
    }

    private static float ratio(float value, float max) {
        return max <= 0f ? 0f : Math.max(0f, Math.min(1f, value / max));
    }

    private static String tr(String key, String fallback) {
        String value = Component.translatable(key).getString();
        return value == null || value.isBlank() || value.equals(key) ? fallback : value;
    }

    private record Row(String label, String value, String unit, int color) {
    }
}