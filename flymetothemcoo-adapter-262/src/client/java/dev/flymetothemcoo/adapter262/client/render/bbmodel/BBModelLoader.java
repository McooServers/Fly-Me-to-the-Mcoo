package dev.flymetothemcoo.adapter262.client.render.bbmodel;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import dev.flymetothemcoo.core.FlyMeToTheMcoo;
import java.io.BufferedReader;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.resources.Resource;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Loads .bbmodel graphs. Prefers server-distributed bytes (G5) cached in memory; falls back to the
 * bundled classpath resource when no distributed copy has arrived yet.
 */
public final class BBModelLoader {
    private static final Logger LOGGER = LoggerFactory.getLogger(FlyMeToTheMcoo.MOD_ID + "/bbmodel");
    private static final Map<Identifier, BBModel> CACHE = new HashMap<>();

    private BBModelLoader() {
    }

    public static BBModel get(Identifier id) {
        BBModel cached = CACHE.get(id);
        if (cached != null) {
            return cached;
        }
        BBModel model = load(id);
        if (model != null) {
            CACHE.put(id, model);
        }
        return model;
    }

    public static BBModel putBytes(Identifier id, byte[] data) {
        try {
            JsonObject json = JsonParser.parseString(new String(data, StandardCharsets.UTF_8))
                    .getAsJsonObject();
            BBModel model = new BBModel(json, id);
            CACHE.put(id, model);
            LOGGER.info("Loaded distributed .bbmodel {} ({} objects, {} textures)", id,
                    model.objects.size(), model.textures.size());
            return model;
        } catch (Exception exception) {
            LOGGER.error("Invalid distributed .bbmodel {}", id, exception);
            return null;
        }
    }

    private static BBModel load(Identifier id) {
        try {
            Resource resource = Minecraft.getInstance().getResourceManager().getResource(id).orElse(null);
            if (resource == null) {
                LOGGER.warn("Missing .bbmodel resource: {}", id);
                return null;
            }
            try (BufferedReader reader = resource.openAsReader()) {
                JsonObject json = JsonParser.parseReader(reader).getAsJsonObject();
                BBModel model = new BBModel(json, id);
                LOGGER.info("Loaded .bbmodel {} ({} objects, {} textures)", id, model.objects.size(),
                        model.textures.size());
                return model;
            }
        } catch (Exception exception) {
            LOGGER.error("Could not load .bbmodel {}", id, exception);
            return null;
        }
    }
}