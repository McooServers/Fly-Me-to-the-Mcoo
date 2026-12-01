package dev.flymetothemcoo.adapter262.client.net;

import dev.flymetothemcoo.adapter262.client.render.bbmodel.BBModelLoader;
import dev.flymetothemcoo.adapter262.net.VehicleProtocol.ManifestEntry;
import dev.flymetothemcoo.adapter262.net.VehicleProtocol.ManifestPayload;
import dev.flymetothemcoo.adapter262.net.VehicleProtocol.ModelDataPayload;
import dev.flymetothemcoo.core.FlyMeToTheMcoo;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.resources.Identifier;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public final class ClientModelCache {
    private static final Logger LOGGER = LoggerFactory.getLogger(FlyMeToTheMcoo.MOD_ID + "/modelcache");
    private static final Map<String, String> HASHES = new HashMap<>();
    private static final Set<String> RECEIVED_FILES = new HashSet<>();
    private static volatile long version;

    private ClientModelCache() {
    }

    public static void accept(ManifestPayload payload) {
        HASHES.clear();
        for (ManifestEntry entry : payload.entries()) {
            HASHES.put(entry.id(), entry.modelHash());
        }
        version = payload.definitionVersion();
    }

    public static void acceptModel(ModelDataPayload payload) {
        Identifier id = Identifier.fromNamespaceAndPath(FlyMeToTheMcoo.MOD_ID, "objects/" + payload.file());
        BBModelLoader.putBytes(id, payload.data());
        RECEIVED_FILES.add(payload.file());
        try {
            Path dir = FabricLoader.getInstance().getConfigDir()
                    .resolve(FlyMeToTheMcoo.MOD_ID).resolve("cache");
            Files.createDirectories(dir);
            Files.write(dir.resolve(payload.file()), payload.data());
        } catch (Exception exception) {
            LOGGER.warn("Could not persist model cache {}: {}", payload.file(), exception.toString());
        }
    }

    public static long version() {
        return version;
    }

    public static int size() {
        return HASHES.size();
    }

    public static String hashOf(String definitionId) {
        return HASHES.get(definitionId);
    }

    public static int modelCount() {
        return RECEIVED_FILES.size();
    }
}