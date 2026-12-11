package dev.flymetothemcoo.adapter262.lang;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;
import org.junit.jupiter.api.Test;

/**
 * Guards the user-visible Wave-2 strings. Both locales must contain the new key bindings and all
 * four authoritative state messages, and neither locale may drift into a different key set.
 */
class LangKeysTest {
    private static final List<String> REQUIRED = List.of(
            "key.flymetothemcoo.toggle_lights",
            "key.flymetothemcoo.toggle_landing_gear",
            "flymetothemcoo.hud.lights_on",
            "flymetothemcoo.hud.lights_off",
            "flymetothemcoo.hud.gear_deployed",
            "flymetothemcoo.hud.gear_retracted",
            "flymetothemcoo.hint.dismount_onboard");

    @Test
    void bothLocalesContainEveryWaveTwoKey() throws IOException {
        JsonObject zh = read("zh_cn.json");
        JsonObject en = read("en_us.json");
        for (String key : REQUIRED) {
            assertTrue(zh.has(key), "zh_cn missing " + key);
            assertTrue(en.has(key), "en_us missing " + key);
            assertFalse(zh.get(key).getAsString().isBlank(), "zh_cn blank " + key);
            assertFalse(en.get(key).getAsString().isBlank(), "en_us blank " + key);
        }
        assertEquals(new TreeSet<>(zh.keySet()), new TreeSet<>(en.keySet()),
                "locale key sets must stay in lockstep");
    }

    private static JsonObject read(String fileName) throws IOException {
        Path path = langPath(fileName);
        return JsonParser.parseString(Files.readString(path, StandardCharsets.UTF_8))
                .getAsJsonObject();
    }

    private static Path langPath(String fileName) throws IOException {
        Path relative = Path.of("flymetothemcoo-mod", "src", "main", "resources", "assets",
                "flymetothemcoo", "lang", fileName);
        if (Files.isRegularFile(relative)) {
            return relative;
        }
        Path parent = Path.of("..").resolve(relative);
        if (Files.isRegularFile(parent)) {
            return parent;
        }
        throw new IOException("lang file not found: " + relative.toAbsolutePath());
    }
}