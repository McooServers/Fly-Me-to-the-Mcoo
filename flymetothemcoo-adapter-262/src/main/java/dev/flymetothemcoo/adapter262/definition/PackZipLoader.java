package dev.flymetothemcoo.adapter262.definition;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import dev.flymetothemcoo.adapter262.definition.LoadedPack.PackAssetData;
import dev.flymetothemcoo.core.VehicleDefinition;
import dev.flymetothemcoo.core.pack.JsoncStripper;
import dev.flymetothemcoo.core.pack.PackAssetRef;
import dev.flymetothemcoo.core.pack.PackReloadPlanner.EntryResult;
import dev.flymetothemcoo.core.pack.PackSecurity;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;
import org.slf4j.Logger;

/**
 * Loads a 1-pack-1-vehicle {@code .zip} archive with path-traversal/size/PNG safety checks, JSONC
 * stripping, strict manifest validation, and SHA-256 hashing of {@code .bbmodel} and external
 * {@code .png} textures.
 */
public final class PackZipLoader {
    private PackZipLoader() {
    }

    public static EntryResult<LoadedPack> loadZip(Path zipPath, Logger logger) {
        String sourceKey = "zip:" + zipPath.getFileName().toString();
        try {
            if (Files.isSymbolicLink(zipPath)) {
                return EntryResult.failure(sourceKey, "Symbolic link pack archive rejected");
            }
            if (!Files.isRegularFile(zipPath)) {
                return EntryResult.failure(sourceKey, "Not a regular file");
            }
            long zipSize = Files.size(zipPath);
            if (zipSize <= 0 || zipSize > PackSecurity.MAX_ZIP_BYTES) {
                return EntryResult.failure(sourceKey,
                        "Pack archive size out of bounds (" + zipSize + " bytes)");
            }

            Map<String, byte[]> entries = readZipEntriesSafely(zipPath);
            byte[] manifestBytes = entries.get("vehicle.jsonc");
            String manifestName = "vehicle.jsonc";
            if (manifestBytes == null) {
                manifestBytes = entries.get("vehicle.json");
                manifestName = "vehicle.json";
            }
            if (manifestBytes == null) {
                return EntryResult.failure(sourceKey, "Missing vehicle.jsonc / vehicle.json in zip root");
            }

            String stripped = JsoncStripper.strip(new String(manifestBytes, StandardCharsets.UTF_8));
            JsonObject root = JsonParser.parseString(stripped).getAsJsonObject();
            VehicleDefinition definition = DefinitionLoader.parseJsonObject(
                    root, sourceKey + "!" + manifestName, true, logger);
            if (definition == null) {
                return EntryResult.failure(sourceKey, "Schema version newer than supported");
            }

            String modelFile = PackSecurity.sanitizeFileName(definition.modelFile());
            byte[] modelBytes = findEntryBytes(entries, modelFile,
                    "objects/" + modelFile,
                    "assets/flymetothemcoo/objects/" + modelFile);
            if (modelBytes == null || modelBytes.length == 0) {
                return EntryResult.failure(sourceKey, "Missing model file in zip: " + modelFile);
            }

            JsonObject bbJson = JsonParser.parseString(new String(modelBytes, StandardCharsets.UTF_8))
                    .getAsJsonObject();
            List<PackAssetData> assets = new ArrayList<>();
            assets.add(new PackAssetData(
                    new PackAssetRef(definition.id(), PackAssetRef.KIND_MODEL, modelFile,
                            PackSecurity.sha256Hex(modelBytes), modelBytes.length),
                    modelBytes));

            Set<String> requiredTextures = collectExternalTextures(definition, bbJson);
            for (String texRef : requiredTextures) {
                String texLeaf = PackSecurity.sanitizeFileName(texRef);
                byte[] texBytes = findEntryBytes(entries,
                        "textures/" + texLeaf,
                        "textures/entity/" + texLeaf,
                        texLeaf,
                        "assets/flymetothemcoo/textures/entity/" + texLeaf);
                if (texBytes == null || texBytes.length == 0) {
                    return EntryResult.failure(sourceKey, "Missing external texture PNG in zip: " + texRef);
                }
                PackSecurity.validatePngHeader(texBytes, PackSecurity.MAX_TEXTURE_DIMENSION);
                assets.add(new PackAssetData(
                        new PackAssetRef(definition.id(), PackAssetRef.KIND_TEXTURE, texLeaf,
                                PackSecurity.sha256Hex(texBytes), texBytes.length),
                        texBytes));
            }

            return EntryResult.success(sourceKey, definition.id(),
                    new LoadedPack(sourceKey, definition, assets));
        } catch (Exception exception) {
            return EntryResult.failure(sourceKey, exception.getMessage() == null
                    ? exception.toString() : exception.getMessage());
        }
    }

    private static Map<String, byte[]> readZipEntriesSafely(Path zipPath) throws IOException {
        Map<String, byte[]> entries = new LinkedHashMap<>();
        long totalUncompressed = 0L;
        int entryCount = 0;
        byte[] buffer = new byte[8192];

        try (InputStream raw = Files.newInputStream(zipPath);
             ZipInputStream zis = new ZipInputStream(raw, StandardCharsets.UTF_8)) {
            ZipEntry entry;
            while ((entry = zis.getNextEntry()) != null) {
                if (++entryCount > PackSecurity.MAX_ENTRIES) {
                    throw new IllegalArgumentException("Zip exceeds max entry count " + PackSecurity.MAX_ENTRIES);
                }
                String normalized = PackSecurity.normalizeZipEntryPath(entry.getName());
                if (entry.isDirectory()) {
                    zis.closeEntry();
                    continue;
                }
                ByteArrayOutputStream baos = new ByteArrayOutputStream();
                int entryBytes = 0;
                int read;
                while ((read = zis.read(buffer)) != -1) {
                    entryBytes += read;
                    totalUncompressed += read;
                    if (entryBytes > PackSecurity.MAX_ENTRY_BYTES) {
                        throw new IllegalArgumentException("Zip entry exceeds size limit: " + normalized);
                    }
                    if (totalUncompressed > PackSecurity.MAX_UNCOMPRESSED_TOTAL_BYTES) {
                        throw new IllegalArgumentException("Zip uncompressed size exceeds limit");
                    }
                    baos.write(buffer, 0, read);
                }
                entries.put(normalized.toLowerCase(Locale.ROOT), baos.toByteArray());
                zis.closeEntry();
            }
        }
        return entries;
    }

    private static byte[] findEntryBytes(Map<String, byte[]> entries, String... candidates) {
        for (String candidate : candidates) {
            if (candidate == null || candidate.isBlank()) {
                continue;
            }
            byte[] found = entries.get(candidate.toLowerCase(Locale.ROOT));
            if (found != null) {
                return found;
            }
        }
        return null;
    }

    private static Set<String> collectExternalTextures(VehicleDefinition definition, JsonObject bbJson) {
        Set<String> result = new LinkedHashSet<>();
        if (definition.textureFile() != null && !definition.textureFile().isBlank()
                && !definition.textureFile().contains(":")) {
            result.add(definition.textureFile());
        }
        if (bbJson.has("textures") && bbJson.get("textures").isJsonArray()) {
            JsonArray arr = bbJson.getAsJsonArray("textures");
            for (JsonElement elem : arr) {
                if (!elem.isJsonObject()) {
                    continue;
                }
                JsonObject texObj = elem.getAsJsonObject();
                if (texObj.has("name") && !texObj.get("name").isJsonNull()) {
                    String name = texObj.get("name").getAsString();
                    if (!name.isBlank() && !name.contains(":")) {
                        result.add(name);
                    }
                }
            }
        }
        return result;
    }
}
