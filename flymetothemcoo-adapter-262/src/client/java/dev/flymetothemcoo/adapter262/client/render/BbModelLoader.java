package dev.flymetothemcoo.adapter262.client.render;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import dev.flymetothemcoo.core.FlyMeToTheMcoo;
import java.io.BufferedReader;
import java.util.HashMap;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.resources.Resource;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Loads bundled .bbmodel resources from the client resource manager. Server-distributed model
 * bytes will replace this path in G5.
 */
public final class BbModelLoader {
    private static final Logger LOGGER = LoggerFactory.getLogger(FlyMeToTheMcoo.MOD_ID + "/bbmodel");
    private static final Map<Identifier, BbModel> CACHE = new HashMap<>();

    private BbModelLoader() {
    }

    public static BbModel get(Identifier id) {
        BbModel cached = CACHE.get(id);
        if (cached != null) {
            return cached;
        }

        BbModel model = load(id);
        CACHE.put(id, model);
        return model;
    }

    private static BbModel load(Identifier id) {
        try {
            Resource resource = Minecraft.getInstance().getResourceManager().getResource(id).orElse(null);
            if (resource == null) {
                LOGGER.warn("Missing .bbmodel resource: {}", id);
                return BbModel.EMPTY;
            }
            try (BufferedReader reader = resource.openAsReader()) {
                JsonObject json = JsonParser.parseReader(reader).getAsJsonObject();
                BbModel model = BbModel.parse(json);
                LOGGER.info("Loaded .bbmodel {} ({} cubes)", id, model.cubes.size());
                return model;
            }
        } catch (Exception exception) {
            LOGGER.error("Could not load .bbmodel {}", id, exception);
            return BbModel.EMPTY;
        }
    }
}