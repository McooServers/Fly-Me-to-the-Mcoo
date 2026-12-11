package dev.flymetothemcoo.adapter262.client.input;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;
import org.junit.jupiter.api.Test;

/**
 * Pure tests for the vanilla {@code mount.onboard} overlay rewrite. No Minecraft client starts;
 * only the chat component tree and the shipped language files are inspected.
 */
class DismountOnboardHintTest {
    @Test
    void managedProxyMountHintNamesTheRebindableDismountKey() {
        Component vanilla = Component.translatable(DismountOnboardHint.VANILLA_KEY,
                Component.literal("Left Shift"));
        Component customKey = Component.literal("R");

        Component replaced = DismountOnboardHint.replace(vanilla, true, customKey);

        assertNotSame(vanilla, replaced);
        assertTrue(replaced.getContents() instanceof TranslatableContents);
        TranslatableContents contents = (TranslatableContents) replaced.getContents();
        assertEquals(DismountOnboardHint.REPLACEMENT_KEY, contents.getKey());
        assertEquals(1, contents.getArgs().length);
        assertEquals(customKey, contents.getArgs()[0]);
    }

    @Test
    void vanillaHorseBoatAndMinecartKeepTheOriginalHint() {
        Component vanilla = Component.translatable(DismountOnboardHint.VANILLA_KEY,
                Component.literal("Left Shift"));

        assertSame(vanilla, DismountOnboardHint.replace(vanilla, false, Component.literal("R")));
    }

    @Test
    void unrelatedOrNonTranslatableMessagesAreNeverRewritten() {
        Component airHint = Component.translatable("flymetothemcoo.hint.dismount_air",
                Component.literal("R"));
        Component literal = Component.literal("mount.onboard");

        assertSame(airHint, DismountOnboardHint.replace(airHint, true, Component.literal("R")));
        assertSame(literal, DismountOnboardHint.replace(literal, true, Component.literal("R")));
        assertNull(DismountOnboardHint.replace(null, true, Component.literal("R")));
        assertFalse(DismountOnboardHint.isVanillaOnboardMessage(null));
        assertFalse(DismountOnboardHint.isVanillaOnboardMessage(literal));
    }

    @Test
    void bothLocalesShipTheNewOnboardHint() throws IOException {
        assertLangKey("zh_cn.json", DismountOnboardHint.REPLACEMENT_KEY, "按 %s 脱离载具");
        assertLangKey("en_us.json", DismountOnboardHint.REPLACEMENT_KEY,
                "Press %s to dismount vehicle");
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