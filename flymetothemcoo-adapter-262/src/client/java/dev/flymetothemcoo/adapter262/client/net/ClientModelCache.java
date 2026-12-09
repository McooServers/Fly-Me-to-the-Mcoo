package dev.flymetothemcoo.adapter262.client.net;

import dev.flymetothemcoo.adapter262.client.render.bbmodel.BBModelLoader;
import dev.flymetothemcoo.adapter262.net.VehicleProtocol.ManifestEntry;
import dev.flymetothemcoo.adapter262.net.VehicleProtocol.ManifestPayload;
import dev.flymetothemcoo.adapter262.net.VehicleProtocol.ModelDataPayload;
import dev.flymetothemcoo.core.FlyMeToTheMcoo;
import dev.flymetothemcoo.core.ProxyModelRegistry;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.resources.Identifier;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public final class ClientModelCache {
    private static final Logger LOGGER = LoggerFactory.getLogger(FlyMeToTheMcoo.MOD_ID + "/modelcache");
    private static final Map<String, String> HASHES = new ConcurrentHashMap<>();
    private static final Map<String, String> DEFINITION_MODEL_FILES = new ConcurrentHashMap<>();
    private static final Set<String> RECEIVED_FILES = ConcurrentHashMap.newKeySet();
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
        if (!ProxyModelRegistry.isSafeModelFileName(payload.file())) {
            LOGGER.warn("Rejected unsafe model filename {}", payload.file());
            return;
        }
        Identifier id = resolveIdentifier(payload.file());
        if (id == null) {
            return;
        }
        BBModelLoader.putBytes(id, payload.data());
        RECEIVED_FILES.add(payload.file());
        if (payload.definitionId() != null && !payload.definitionId().isBlank()) {
            DEFINITION_MODEL_FILES.put(payload.definitionId(), payload.file());
        }
        try {
            Path dir = FabricLoader.getInstance().getConfigDir()
                    .resolve(FlyMeToTheMcoo.MOD_ID).resolve("cache");
            Files.createDirectories(dir);
            Files.write(dir.resolve(payload.file()), payload.data());
        } catch (Exception exception) {
            LOGGER.warn("Could not persist model cache {}: {}", payload.file(), exception.toString());
        }
    }

    public static String modelFileOf(String definitionId) {
        return definitionId == null ? null : DEFINITION_MODEL_FILES.get(definitionId);
    }

    public static Identifier resolveIdentifier(String modelFile) {
        if (!ProxyModelRegistry.isSafeModelFileName(modelFile)) {
            return null;
        }
        return Identifier.fromNamespaceAndPath(FlyMeToTheMcoo.MOD_ID, "objects/" + modelFile);
    }

    public static void clear() {
        HASHES.clear();
        DEFINITION_MODEL_FILES.clear();
        RECEIVED_FILES.clear();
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
