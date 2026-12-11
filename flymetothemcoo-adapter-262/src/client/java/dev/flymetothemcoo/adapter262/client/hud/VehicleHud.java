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
    private static final String VALUE_WIDTH_SAMPLE = "100.0";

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
                new Row(tr("hud.flymetothemcoo.health", "Durability"),
                        Integer.toString(percent(payload.health(), payload.maxHealth())),
                        percent, HEALTH_COLOR),
                new Row(tr("hud.flymetothemcoo.throttle", "Throttle"),
                        Integer.toString(percent(payload.throttle(), 1f)), percent, THROTTLE_COLOR),
                new Row(tr("hud.flymetothemcoo.altitude", "Altitude"),
                        Long.toString(Math.round(payload.altitude())),
                        tr("hud.flymetothemcoo.unit.meters", "m"), ALTITUDE_COLOR));

        // Font-measured columns: compact but stable, so changing digits never shifts the unit column.
        float labelWidth = 0f;
        float valueWidth = font.width(VALUE_WIDTH_SAMPLE);
        float unitWidth = 0f;
        for (Row row : rows) {
            labelWidth = Math.max(labelWidth, font.width(row.label()));
            valueWidth = Math.max(valueWidth, font.width(row.value()));
            unitWidth = Math.max(unitWidth, font.width(row.unit()));
        }
        float labelToValueGap = font.width("  ");
        float valueToUnitGap = font.width(" ");
        int contentWidth = Math.round(labelWidth + labelToValueGap + valueWidth + valueToUnitGap
                + unitWidth);
        int contentHeight = font.lineHeight * ROWS + 2;
        int panelWidth = contentWidth + PADDING * 2;
        int panelHeight = contentHeight + PADDING * 2;
        int guiWidth = extractor.guiWidth();
        int guiHeight = extractor.guiHeight();
        int panelX = switch (corner) {
            case TOP_LEFT, BOTTOM_LEFT -> MARGIN;
            default -> Math.max(MARGIN, guiWidth - panelWidth - MARGIN);
        };
        int panelY = switch (corner) {
            case TOP_LEFT, TOP_RIGHT -> MARGIN;
            default -> Math.max(MARGIN, guiHeight - panelHeight - MARGIN);
        };
        int x = panelX + PADDING;
        int y = panelY + PADDING;

        extractor.fill(panelX, panelY, panelX + panelWidth, panelY + panelHeight, PANEL_COLOR);
        int labelX = x;
        int valueX = Math.round(labelX + labelWidth + labelToValueGap);
        int unitX = Math.round(valueX + valueWidth + valueToUnitGap);
        for (int i = 0; i < rows.size(); i++) {
            Row row = rows.get(i);
            int rowY = y + i * font.lineHeight;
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