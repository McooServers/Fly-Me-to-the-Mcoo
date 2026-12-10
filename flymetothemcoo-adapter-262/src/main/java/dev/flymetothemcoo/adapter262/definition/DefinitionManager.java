package dev.flymetothemcoo.adapter262.definition;

import dev.flymetothemcoo.adapter262.definition.LoadedPack.PackAssetData;
import dev.flymetothemcoo.core.FlyMeToTheMcoo;
import dev.flymetothemcoo.core.VehicleDefinition;
import dev.flymetothemcoo.core.VehicleDefinitionRegistry;
import dev.flymetothemcoo.core.pack.PackAssetRef;
import dev.flymetothemcoo.core.pack.PackReloadPlanner;
import dev.flymetothemcoo.core.pack.PackReloadPlanner.EntryResult;
import dev.flymetothemcoo.core.pack.PackReloadPlanner.PlanResult;
import dev.flymetothemcoo.core.pack.PackSecurity;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.DirectoryStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import org.slf4j.Logger;

/**
 * Loads 1-pack-1-vehicle {@code .zip} packs under {@code config/flymetothemcoo/packs/*.zip} plus
 * legacy {@code vehicles/<id>/vehicle.json} folders with single-pack error isolation and atomic
 * per-pack snapshot replacement.
 */
public final class DefinitionManager {
    private static volatile VehicleDefinitionRegistry current = VehicleDefinitionRegistry.empty();
    private static volatile Map<String, LoadedPack> currentPacksBySource = Map.of();
    private static volatile Map<String, LoadedPack> currentPacksByDefId = Map.of();
    private static volatile Map<String, PackAssetData> currentAssetsBySha256 = Map.of();

    private DefinitionManager() {
    }

    public record ReloadReport(
            VehicleDefinitionRegistry registry,
            Set<String> removedDefIds,
            List<String> errors,
            int loadedCount) {
    }

    public static VehicleDefinitionRegistry current() {
        return current;
    }

    public static synchronized VehicleDefinitionRegistry reload(Path configRoot, Logger logger) {
        return reloadWithReport(configRoot, logger).registry();
    }

    public static synchronized ReloadReport reloadWithReport(Path configRoot, Logger logger) {
        List<EntryResult<LoadedPack>> scanned = new ArrayList<>();

        Path packsDir = configRoot.resolve(FlyMeToTheMcoo.MOD_ID).resolve("packs");
        ensureDirectory(packsDir, logger);
        List<Path> zipFiles = new ArrayList<>();
        if (Files.isDirectory(packsDir)) {
            try (DirectoryStream<Path> stream = Files.newDirectoryStream(packsDir,
                    path -> path.getFileName().toString().toLowerCase(Locale.ROOT).endsWith(".zip"))) {
                stream.forEach(zipFiles::add);
            } catch (IOException exception) {
                logger.error("Failed to scan vehicle pack directory {}", packsDir, exception);
            }
        }
        zipFiles.sort(Comparator.comparing(path -> path.getFileName().toString().toLowerCase(Locale.ROOT)));
        for (Path zipFile : zipFiles) {
            EntryResult<LoadedPack> result = PackZipLoader.loadZip(zipFile, logger);
            if (result.succeeded()) {
                logger.info("event=pack.loaded pack={} id={} type={} assets={}",
                        zipFile.getFileName(), result.definitionId(),
                        result.value().definition().type(), result.value().assets().size());
            } else {
                logger.error("event=pack.isolated pack={} detail={}", zipFile.getFileName(), result.error());
            }
            scanned.add(result);
        }

        // Legacy folder definitions (kept only when not duplicated by a zip pack)
        Path vehiclesDir = configRoot.resolve(FlyMeToTheMcoo.MOD_ID).resolve("vehicles");
        if (Files.isDirectory(vehiclesDir)) {
            List<Path> dirs = new ArrayList<>();
            try (DirectoryStream<Path> stream = Files.newDirectoryStream(vehiclesDir, Files::isDirectory)) {
                stream.forEach(dirs::add);
            } catch (IOException exception) {
                logger.error("Failed to scan legacy vehicle folder {}", vehiclesDir, exception);
            }
            dirs.sort(Comparator.comparing(path -> path.getFileName().toString().toLowerCase(Locale.ROOT)));
            for (Path dir : dirs) {
                Path json = dir.resolve("vehicle.json");
                if (!Files.isRegularFile(json)) {
                    continue;
                }
                String sourceKey = "dir:" + dir.getFileName();
                try {
                    VehicleDefinition def = DefinitionLoader.parse(json, logger);
                    if (def == null) {
                        continue;
                    }
                    List<PackAssetData> assets = loadLegacyAssets(dir, def);
                    scanned.add(EntryResult.success(sourceKey, def.id(),
                            new LoadedPack(sourceKey, def, assets)));
                    logger.info("Loaded vehicle definition {} ({})", def.id(), def.type());
                } catch (Exception exception) {
                    logger.error("Failed to load legacy definition {}: {}", json, exception.toString());
                    scanned.add(EntryResult.failure(sourceKey, exception.getMessage() == null
                            ? exception.toString() : exception.getMessage()));
                }
            }
        }

        PlanResult<LoadedPack> plan = PackReloadPlanner.merge(
                currentPacksBySource, pack -> pack.definition().id(), scanned);
        for (String error : plan.errors()) {
            logger.warn("event=pack.isolated detail={}", error);
        }

        Map<String, VehicleDefinition> defs = new LinkedHashMap<>();
        Map<String, PackAssetData> bySha = new LinkedHashMap<>();
        for (LoadedPack pack : plan.nextByDefId().values()) {
            defs.put(pack.definition().id(), pack.definition());
            for (PackAssetData asset : pack.assets()) {
                bySha.putIfAbsent(asset.ref().sha256(), asset);
            }
        }

        long version = System.currentTimeMillis();
        VehicleDefinitionRegistry nextRegistry = new VehicleDefinitionRegistry(defs, version);
        currentPacksBySource = plan.nextBySource();
        currentPacksByDefId = plan.nextByDefId();
        currentAssetsBySha256 = Collections.unmodifiableMap(bySha);
        current = nextRegistry;

        logger.info("Vehicle definitions reloaded: {} definition(s), {} pack asset(s), {} removed, {} error(s), version {}",
                nextRegistry.size(), bySha.size(), plan.removedDefIds().size(), plan.errors().size(), version);
        return new ReloadReport(nextRegistry, plan.removedDefIds(), plan.errors(), nextRegistry.size());
    }

    public static void set(VehicleDefinitionRegistry registry) {
        current = registry;
        currentPacksBySource = Map.of();
        currentPacksByDefId = Map.of();
        currentAssetsBySha256 = Map.of();
    }

    /**
     * Returns every distributable asset ({@code MODEL}, {@code TEXTURE}, and {@code LANG}) across all
     * active packs. v3 asset distribution is content-addressed and includes language overlays.
     */
    public static List<PackAssetData> allAssets() {
        List<PackAssetData> result = new ArrayList<>();
        for (LoadedPack pack : currentPacksByDefId.values()) {
            result.addAll(pack.assets());
        }
        return Collections.unmodifiableList(result);
    }

    /** Model and texture assets only; legacy accessor kept for PoC tooling and tests. */
    public static List<PackAssetData> allPackAssets() {
        List<PackAssetData> result = new ArrayList<>();
        for (LoadedPack pack : currentPacksByDefId.values()) {
            for (PackAssetData asset : pack.assets()) {
                if (!PackAssetRef.KIND_LANG.equals(asset.ref().kind())) {
                    result.add(asset);
                }
            }
        }
        return Collections.unmodifiableList(result);
    }

    /** Language overlay assets. */
    public static List<PackAssetData> allLangAssets() {
        List<PackAssetData> result = new ArrayList<>();
        for (LoadedPack pack : currentPacksByDefId.values()) {
            for (PackAssetData asset : pack.assets()) {
                if (PackAssetRef.KIND_LANG.equals(asset.ref().kind())) {
                    result.add(asset);
                }
            }
        }
        return Collections.unmodifiableList(result);
    }

    public static Optional<PackAssetData> assetBySha256(String sha256) {
        return Optional.ofNullable(sha256 == null ? null : currentAssetsBySha256.get(sha256));
    }

    private static void ensureDirectory(Path dir, Logger logger) {
        try {
            if (!Files.exists(dir)) {
                Files.createDirectories(dir);
            }
        } catch (IOException exception) {
            logger.warn("Could not create packs directory {}: {}", dir, exception.toString());
        }
    }

    private static List<PackAssetData> loadLegacyAssets(Path dir, VehicleDefinition def) {
        List<PackAssetData> assets = new ArrayList<>();
        if (def.modelFile() != null && !def.modelFile().isBlank()) {
            byte[] modelBytes = readFolderOrResource(dir, def.modelFile(),
                    "/assets/" + FlyMeToTheMcoo.MOD_ID + "/objects/" + def.modelFile());
            if (modelBytes != null && modelBytes.length > 0) {
                assets.add(new PackAssetData(
                        new PackAssetRef(def.id(), PackAssetRef.KIND_MODEL, def.modelFile(),
                                PackSecurity.sha256Hex(modelBytes), modelBytes.length),
                        modelBytes));
            }
        }
        if (def.textureFile() != null && !def.textureFile().isBlank() && !def.textureFile().contains(":")) {
            byte[] texBytes = readFolderOrResource(dir, def.textureFile(),
                    "/assets/" + FlyMeToTheMcoo.MOD_ID + "/textures/entity/" + def.textureFile());
            if (texBytes != null && texBytes.length > 0) {
                assets.add(new PackAssetData(
                        new PackAssetRef(def.id(), PackAssetRef.KIND_TEXTURE, def.textureFile(),
                                PackSecurity.sha256Hex(texBytes), texBytes.length),
                        texBytes));
            }
        }
        return assets;
    }

    private static byte[] readFolderOrResource(Path dir, String fileName, String classpathFallback) {
        try {
            Path local = dir.resolve(PackSecurity.sanitizeFileName(fileName));
            if (Files.isRegularFile(local)) {
                return Files.readAllBytes(local);
            }
            try (InputStream in = DefinitionManager.class.getResourceAsStream(classpathFallback)) {
                return in == null ? null : in.readAllBytes();
            }
        } catch (Exception ignored) {
            return null;
        }
    }
}
