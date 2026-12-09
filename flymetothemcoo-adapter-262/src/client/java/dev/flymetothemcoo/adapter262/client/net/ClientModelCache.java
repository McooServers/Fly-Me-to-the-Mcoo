package dev.flymetothemcoo.adapter262.client.net;

import com.mojang.blaze3d.platform.NativeImage;
import dev.flymetothemcoo.adapter262.client.render.bbmodel.BBModelLoader;
import dev.flymetothemcoo.adapter262.client.render.bbmodel.BBTexture;
import dev.flymetothemcoo.adapter262.net.VehicleProtocol.ClientHelloPayload;
import dev.flymetothemcoo.adapter262.net.VehicleProtocol.ManifestAssetEntry;
import dev.flymetothemcoo.adapter262.net.VehicleProtocol.ManifestPayload;
import dev.flymetothemcoo.adapter262.net.VehicleProtocol.ModelDataPayload;
import dev.flymetothemcoo.core.FlyMeToTheMcoo;
import dev.flymetothemcoo.core.ProxyModelRegistry;
import dev.flymetothemcoo.core.pack.PackAssetRef;
import dev.flymetothemcoo.core.pack.PackSecurity;
import java.io.IOException;
import java.nio.file.DirectoryStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ServerData;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.resources.Identifier;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Per-server SHA-256 client asset cache for distributed {@code .bbmodel} and external {@code .png}
 * textures ({@link DynamicTexture}), with D13 manifest pruning and local hash-hit hydration.
 */
public final class ClientModelCache {
    private static final Logger LOGGER = LoggerFactory.getLogger(FlyMeToTheMcoo.MOD_ID + "/modelcache");
    private static final Map<String, ManifestAssetEntry> ACTIVE_ASSETS = new ConcurrentHashMap<>();
    private static final Map<String, String> DEFINITION_MODEL_FILES = new ConcurrentHashMap<>();
    private static final Map<String, Set<String>> DEFINITION_TEXTURES = new ConcurrentHashMap<>();
    private static final Map<String, Identifier> DYNAMIC_TEXTURES = new ConcurrentHashMap<>();
    private static final Set<String> DISTRIBUTED_MODELS = ConcurrentHashMap.newKeySet();
    private static final Map<String, byte[]> VERIFIED_DISK_BLOBS = new ConcurrentHashMap<>();
    private static volatile long version;
    private static volatile String currentServerKey = "local";
    private static volatile boolean helloPending;

    private ClientModelCache() {
    }

    public static void init() {
        BBTexture.setDynamicTextureResolver(ClientModelCache::resolveDynamicTexture);
    }

    public static void onJoin(Minecraft client) {
        currentServerKey = resolveServerKey(client);
        scanServerDiskCache(currentServerKey);
        helloPending = !trySendHello();
    }

    public static void tick(Minecraft client) {
        if (helloPending && client.level != null && trySendHello()) {
            helloPending = false;
        }
    }

    private static boolean trySendHello() {
        if (!ClientPlayNetworking.canSend(ClientHelloPayload.TYPE)) {
            return false;
        }
        List<String> knownHashes = new ArrayList<>(VERIFIED_DISK_BLOBS.keySet());
        ClientPlayNetworking.send(new ClientHelloPayload(FlyMeToTheMcoo.PROTOCOL_VERSION, knownHashes));
        LOGGER.info("[modelcache] sent ClientHello serverKey={} knownHashes={}",
                currentServerKey, knownHashes.size());
        return true;
    }

    public static void accept(Minecraft client, ManifestPayload payload) {
        version = payload.definitionVersion();

        Set<String> nextDefIds = new HashSet<>(payload.activeDefinitionIds());
        Set<String> nextModelFiles = new HashSet<>();
        Set<String> nextTextureFiles = new HashSet<>();
        Map<String, ManifestAssetEntry> nextAssets = new ConcurrentHashMap<>();
        for (ManifestAssetEntry entry : payload.assets()) {
            nextAssets.put(entryKey(entry.kind(), entry.fileName(), entry.sha256()), entry);
            if (PackAssetRef.KIND_MODEL.equals(entry.kind())) {
                nextModelFiles.add(entry.fileName());
            } else if (PackAssetRef.KIND_TEXTURE.equals(entry.kind())) {
                nextTextureFiles.add(entry.fileName());
            }
        }

        // D13 prune models and textures no longer referenced by any active server definition
        int prunedModels = 0;
        for (String oldModel : new ArrayList<>(DISTRIBUTED_MODELS)) {
            if (!nextModelFiles.contains(oldModel)) {
                BBModelLoader.remove(resolveIdentifier(oldModel));
                DISTRIBUTED_MODELS.remove(oldModel);
                prunedModels++;
            }
        }
        int prunedDefs = 0;
        for (String oldDef : new ArrayList<>(DEFINITION_MODEL_FILES.keySet())) {
            if (!nextDefIds.contains(oldDef)) {
                DEFINITION_MODEL_FILES.remove(oldDef);
                DEFINITION_TEXTURES.remove(oldDef);
                prunedDefs++;
            }
        }
        int prunedTextures = 0;
        for (String oldTex : new ArrayList<>(DYNAMIC_TEXTURES.keySet())) {
            if (!nextTextureFiles.contains(oldTex)) {
                Identifier texId = DYNAMIC_TEXTURES.remove(oldTex);
                if (texId != null) {
                    client.getTextureManager().release(texId);
                }
                prunedTextures++;
            }
        }
        if (prunedModels > 0 || prunedTextures > 0 || prunedDefs > 0) {
            LOGGER.info("[modelcache] pruned models={} textures={} defs={}",
                    prunedModels, prunedTextures, prunedDefs);
        }

        ACTIVE_ASSETS.clear();
        ACTIVE_ASSETS.putAll(nextAssets);

        int cacheHits = 0;
        int pendingDownload = 0;
        for (ManifestAssetEntry entry : payload.assets()) {
            byte[] cached = VERIFIED_DISK_BLOBS.get(entry.sha256());
            if (cached != null) {
                if (applyAsset(client, entry.definitionId(), entry.kind(), entry.fileName(),
                        entry.sha256(), cached, false)) {
                    cacheHits++;
                    continue;
                }
            }
            pendingDownload++;
        }
        LOGGER.info("[modelcache] manifest version={} defs={} assets={} cacheHits={} pendingDownload={}",
                version, nextDefIds.size(), payload.assets().size(), cacheHits, pendingDownload);
    }

    public static void acceptModel(Minecraft client, ModelDataPayload payload) {
        if (!PackSecurity.isValidSha256(payload.sha256())) {
            LOGGER.warn("Rejected asset with invalid SHA-256: {}", payload.sha256());
            return;
        }
        String safeFile;
        try {
            safeFile = PackSecurity.sanitizeFileName(payload.fileName());
        } catch (IllegalArgumentException exception) {
            LOGGER.warn("Rejected unsafe asset filename {}: {}", payload.fileName(), exception.getMessage());
            return;
        }
        String actualSha = PackSecurity.sha256Hex(payload.data());
        if (!actualSha.equals(payload.sha256())) {
            LOGGER.warn("Rejected asset {} due to SHA-256 mismatch (expected={}, actual={})",
                    safeFile, payload.sha256(), actualSha);
            return;
        }
        persistToDiskCache(currentServerKey, actualSha, payload.data());
        VERIFIED_DISK_BLOBS.put(actualSha, payload.data());

        if (applyAsset(client, payload.definitionId(), payload.kind(), safeFile, actualSha,
                payload.data(), true)) {
            LOGGER.info("[modelcache] applied kind={} def={} file={} sha256={} bytes={}",
                    payload.kind(), payload.definitionId(), safeFile, actualSha, payload.data().length);
        }
    }

    private static boolean applyAsset(Minecraft client, String definitionId, String kind,
                                      String fileName, String sha256, byte[] data, boolean reloadHint) {
        if (PackAssetRef.KIND_MODEL.equals(kind)) {
            if (!ProxyModelRegistry.isSafeModelFileName(fileName)) {
                return false;
            }
            Identifier id = resolveIdentifier(fileName);
            if (id == null) {
                return false;
            }
            if (BBModelLoader.putBytes(id, data) == null) {
                return false;
            }
            DISTRIBUTED_MODELS.add(fileName);
            if (definitionId != null && !definitionId.isBlank()) {
                DEFINITION_MODEL_FILES.put(definitionId, fileName);
            }
            return true;
        }
        if (PackAssetRef.KIND_TEXTURE.equals(kind)) {
            try {
                PackSecurity.validatePngHeader(data, PackSecurity.MAX_TEXTURE_DIMENSION);
                NativeImage image = NativeImage.read(data);
                if (image.getWidth() > PackSecurity.MAX_TEXTURE_DIMENSION
                        || image.getHeight() > PackSecurity.MAX_TEXTURE_DIMENSION) {
                    image.close();
                    return false;
                }
                String safeLeaf = PackSecurity.sanitizeFileName(fileName);
                Identifier newId = Identifier.fromNamespaceAndPath(FlyMeToTheMcoo.MOD_ID,
                        "pack_tex/" + sha256.substring(0, 16) + "/" + safeLeaf);
                Identifier previous = DYNAMIC_TEXTURES.put(safeLeaf, newId);
                DynamicTexture dynamicTexture = new DynamicTexture(() -> "flyme_" + safeLeaf, image);
                dynamicTexture.upload();
                client.getTextureManager().register(newId, dynamicTexture);
                if (previous != null && !previous.equals(newId)) {
                    client.getTextureManager().release(previous);
                }
                if (definitionId != null && !definitionId.isBlank()) {
                    DEFINITION_TEXTURES.computeIfAbsent(definitionId, k -> ConcurrentHashMap.newKeySet())
                            .add(safeLeaf);
                }
                LOGGER.info("[modelcache] registered DynamicTexture {} -> {} (sha256={}, reload={})",
                        safeLeaf, newId, sha256.substring(0, 12), reloadHint);
                return true;
            } catch (Exception exception) {
                LOGGER.warn("Failed to register DynamicTexture {} ({}): {}",
                        fileName, sha256, exception.toString());
                return false;
            }
        }
        return false;
    }

    public static Identifier resolveDynamicTexture(String fileName) {
        if (fileName == null || fileName.isBlank()) {
            return null;
        }
        return DYNAMIC_TEXTURES.get(fileName);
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

    public static void clear(Minecraft client) {
        helloPending = false;
        ACTIVE_ASSETS.clear();
        DEFINITION_MODEL_FILES.clear();
        DEFINITION_TEXTURES.clear();
        VERIFIED_DISK_BLOBS.clear();
        for (String modelFile : new ArrayList<>(DISTRIBUTED_MODELS)) {
            BBModelLoader.remove(resolveIdentifier(modelFile));
        }
        DISTRIBUTED_MODELS.clear();
        List<Identifier> texturesToRelease = new ArrayList<>(DYNAMIC_TEXTURES.values());
        DYNAMIC_TEXTURES.clear();
        if (client != null && !texturesToRelease.isEmpty()) {
            client.execute(() -> {
                for (Identifier texId : texturesToRelease) {
                    client.getTextureManager().release(texId);
                }
            });
        }
    }

    public static long version() {
        return version;
    }

    public static int size() {
        return ACTIVE_ASSETS.size();
    }

    public static String hashOf(String definitionId) {
        for (ManifestAssetEntry entry : ACTIVE_ASSETS.values()) {
            if (entry.definitionId().equals(definitionId) && PackAssetRef.KIND_MODEL.equals(entry.kind())) {
                return entry.sha256();
            }
        }
        return null;
    }

    public static int modelCount() {
        return DISTRIBUTED_MODELS.size();
    }

    public static int textureCount() {
        return DYNAMIC_TEXTURES.size();
    }

    private static String resolveServerKey(Minecraft client) {
        ServerData serverData = client == null ? null : client.getCurrentServer();
        if (serverData == null || serverData.ip == null || serverData.ip.isBlank()) {
            return "local";
        }
        return PackSecurity.sha256Hex(serverData.ip.trim().toLowerCase()).substring(0, 16);
    }

    private static Path cacheDir(String serverKey) {
        return FabricLoader.getInstance().getConfigDir()
                .resolve(FlyMeToTheMcoo.MOD_ID).resolve("cache").resolve(serverKey);
    }

    private static void scanServerDiskCache(String serverKey) {
        VERIFIED_DISK_BLOBS.clear();
        Path dir = cacheDir(serverKey);
        if (!Files.isDirectory(dir)) {
            return;
        }
        try (DirectoryStream<Path> stream = Files.newDirectoryStream(dir, "*.bin")) {
            for (Path file : stream) {
                String name = file.getFileName().toString();
                String hash = name.substring(0, name.length() - 4);
                if (!PackSecurity.isValidSha256(hash) || !Files.isRegularFile(file)) {
                    continue;
                }
                byte[] bytes = Files.readAllBytes(file);
                if (hash.equals(PackSecurity.sha256Hex(bytes))) {
                    VERIFIED_DISK_BLOBS.put(hash, bytes);
                } else {
                    LOGGER.warn("[modelcache] Purged corrupt disk cache blob {}", file.getFileName());
                    Files.deleteIfExists(file);
                }
            }
        } catch (IOException exception) {
            LOGGER.warn("Failed scanning client disk cache {}: {}", dir, exception.toString());
        }
    }

    private static void persistToDiskCache(String serverKey, String sha256, byte[] data) {
        try {
            Path dir = cacheDir(serverKey);
            Files.createDirectories(dir);
            Files.write(dir.resolve(sha256 + ".bin"), data);
        } catch (Exception exception) {
            LOGGER.warn("Could not persist model cache {}: {}", sha256, exception.toString());
        }
    }

    private static String entryKey(String kind, String fileName, String sha256) {
        return kind + "|" + fileName + "|" + sha256;
    }
}
