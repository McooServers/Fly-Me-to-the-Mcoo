package dev.flymetothemcoo.adapter262.client.render.bbmodel;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import dev.flymetothemcoo.core.FlyMeToTheMcoo;
import java.io.BufferedReader;
import java.nio.charset.StandardCharsets;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.resources.Resource;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Loads .bbmodel graphs. Prefers server-distributed bytes cached in memory; falls back to the
 * bundled classpath resource when no distributed copy has arrived yet, and suppresses repeated
 * lookups/warnings for missing models so proxy rendering safely falls back without log spam.
 */
public final class BBModelLoader {
    private static final Logger LOGGER = LoggerFactory.getLogger(FlyMeToTheMcoo.MOD_ID + "/bbmodel");
    private static final Map<Identifier, BBModel> CACHE = new ConcurrentHashMap<>();
    private static final Set<Identifier> MISSING = ConcurrentHashMap.newKeySet();

    private BBModelLoader() {
    }

    public static BBModel get(Identifier id) {
        if (id == null || MISSING.contains(id)) {
            return null;
        }
        BBModel cached = CACHE.get(id);
        if (cached != null) {
            return cached;
        }
        BBModel model = load(id);
        if (model != null) {
            CACHE.put(id, model);
        } else {
            MISSING.add(id);
        }
        return model;
    }

    public static boolean isAvailable(Identifier id) {
        return id != null && (CACHE.containsKey(id) || (!MISSING.contains(id) && get(id) != null));
    }

    public static void clearMissing() {
        MISSING.clear();
    }

    public static void remove(Identifier id) {
        if (id != null) {
            CACHE.remove(id);
            MISSING.remove(id);
        }
    }

    public static BBModel putBytes(Identifier id, byte[] data) {
        try {
            JsonObject json = JsonParser.parseString(new String(data, StandardCharsets.UTF_8))
                    .getAsJsonObject();
            BBModel model = new BBModel(json, id);
            CACHE.put(id, model);
            MISSING.remove(id);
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
