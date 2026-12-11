package dev.flymetothemcoo.adapter262.client.hud;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import org.junit.jupiter.api.Test;

/**
 * Pure logic coverage for the low-fuel / low-durability warnings: alert stacking, percent
 * formatting, breathing pulse and the bilingual resource keys. No Minecraft client is started.
 */
class VehicleHudAlertTest {
    private static final float PULSE_MIN = 0.55f;
    private static final float PULSE_MAX = 1.0f;
    private static final long PULSE_PERIOD_MILLIS = 667L;

    @Test
    void activeAlertsCoversFuelHealthBothAndNone() {
        assertEquals(List.of(VehicleHud.AlertKind.LOW_FUEL),
                VehicleHud.activeAlerts(true, false));
        assertEquals(List.of(VehicleHud.AlertKind.LOW_HEALTH),
                VehicleHud.activeAlerts(false, true));
        assertEquals(List.of(VehicleHud.AlertKind.LOW_FUEL, VehicleHud.AlertKind.LOW_HEALTH),
                VehicleHud.activeAlerts(true, true));
        assertTrue(VehicleHud.activeAlerts(false, false).isEmpty());
    }

    @Test
    void alertPercentHandlesBoundariesAndZeroMax() {
        assertEquals(0, VehicleHud.alertPercent(0f, 100f));
        assertEquals(19, VehicleHud.alertPercent(19f, 100f));
        assertEquals(100, VehicleHud.alertPercent(100f, 100f));
        assertEquals(0, VehicleHud.alertPercent(50f, 0f));
        assertEquals(0, VehicleHud.alertPercent(Float.NaN, 100f));
        assertEquals(0, VehicleHud.alertPercent(-10f, 100f));
        assertEquals(100, VehicleHud.alertPercent(140f, 100f));
    }

    @Test
    void alertTextFormatsEscapedPercentWithRootLocale() {
        assertEquals("⚠ 燃料不足（19%）",
                VehicleHud.formatAlertText("⚠ 燃料不足（%s%%）", 19));
        assertEquals("⚠ Low Fuel (0%)",
                VehicleHud.formatAlertText("⚠ Low Fuel (%s%%)", 0));
        assertEquals("⚠ Low Durability (100%)",
                VehicleHud.formatAlertText("⚠ Low Durability (%s%%)", 100));
        assertEquals("plain", VehicleHud.formatAlertText("plain", 42));
        assertEquals("", VehicleHud.formatAlertText("", 42));
        assertEquals("", VehicleHud.formatAlertText(null, 42));
    }

    @Test
    void pulseAlphaStaysReadableAcrossEveryPhase() {
        for (long millis = 0; millis <= 2000; millis += 17) {
            float alpha = VehicleHud.pulseAlpha(millis);
            assertTrue(alpha >= PULSE_MIN && alpha <= PULSE_MAX,
                    "pulse out of readable range at " + millis + "ms: " + alpha);
        }
        assertEquals(VehicleHud.pulseAlpha(0), VehicleHud.pulseAlpha(PULSE_PERIOD_MILLIS),
                0.0001f);
        assertEquals(VehicleHud.pulseAlpha(167), VehicleHud.pulseAlpha(167 + PULSE_PERIOD_MILLIS),
                0.0001f);
        assertEquals(VehicleHud.pulseAlpha(0), VehicleHud.pulseAlpha(PULSE_PERIOD_MILLIS * 1000),
                0.0001f);
    }

    @Test
    void pulseTintKeepsTheAlphaAndOnlyDimsRgb() {
        int base = 0xFFFFD166;
        assertEquals(base, VehicleHud.pulseTint(base, 1f));
        assertEquals(0xFF, (VehicleHud.pulseTint(base, PULSE_MIN) >>> 24) & 0xFF);
        for (long millis = 0; millis <= 2000; millis += 111) {
            int tinted = VehicleHud.pulseTint(base, VehicleHud.pulseAlpha(millis));
            assertEquals(0xFF, (tinted >>> 24) & 0xFF,
                    "alpha must never fade at " + millis + "ms");
            assertTrue(((tinted >>> 16) & 0xFF) <= 0xFF);
            assertTrue(((tinted >>> 8) & 0xFF) <= 0xD1);
            assertTrue((tinted & 0xFF) <= 0x66);
        }
    }

    @Test
    void languageFilesContainTheThreeNewKeys() throws IOException {
        assertLangKey("zh_cn.json", "hud.flymetothemcoo.alert.low_fuel",
                "⚠ 燃料不足（%s%%）");
        assertLangKey("zh_cn.json", "hud.flymetothemcoo.alert.low_health",
                "⚠ 耐久过低（%s%%）");
        assertLangKey("zh_cn.json", "flymetothemcoo.hint.not_owner", "该载具属于其他玩家");
        assertLangKey("en_us.json", "hud.flymetothemcoo.alert.low_fuel",
                "⚠ Low Fuel (%s%%)");
        assertLangKey("en_us.json", "hud.flymetothemcoo.alert.low_health",
                "⚠ Low Durability (%s%%)");
        assertLangKey("en_us.json", "flymetothemcoo.hint.not_owner",
                "This vehicle belongs to another player.");
    }

    private static void assertLangKey(String fileName, String key, String expected)
            throws IOException {
        JsonObject json = JsonParser.parseString(Files.readString(locateLang(fileName),
                StandardCharsets.UTF_8)).getAsJsonObject();
        assertTrue(json.has(key), fileName + " is missing key " + key);
        assertEquals(expected, json.get(key).getAsString(), fileName + " key " + key);
    }

    private static Path locateLang(String fileName) {
        Path direct = Path.of("..", "flymetothemcoo-mod", "src", "main", "resources",
                "assets", "flymetothemcoo", "lang", fileName);
        if (Files.isRegularFile(direct)) {
            return direct;
        }
        Path nested = Path.of("flymetothemcoo-mod", "src", "main", "resources",
                "assets", "flymetothemcoo", "lang", fileName);
        assertTrue(Files.isRegularFile(nested), "language file not found: " + fileName);
        return nested;
    }
}