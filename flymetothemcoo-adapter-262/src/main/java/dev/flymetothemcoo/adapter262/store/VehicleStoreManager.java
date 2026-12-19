package dev.flymetothemcoo.adapter262.store;

import dev.flymetothemcoo.core.FlyMeToTheMcoo;
import java.nio.file.Path;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.dimension.DimensionType;
import net.minecraft.world.level.storage.LevelResource;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Per-server {@link VehicleStore} access point.
 *
 * <p>{@code MinecraftServer#overworld()} and {@code SavedDataStorage#computeIfAbsent} are not
 * free: JFR showed the per-tick call path taking the server profiler thread-local and a linked
 * hash lookup. The store instance is stable for a server's lifetime, so cache it by server
 * identity and clear it on {@code SERVER_STOPPED}.</p>
 */
public final class VehicleStoreManager {
    private static final Logger LOGGER =
            LoggerFactory.getLogger(FlyMeToTheMcoo.MOD_ID + "/store");

    private static volatile MinecraftServer cachedServer;
    private static volatile VehicleStore cachedStore;
    private static volatile MinecraftServer backupServer;

    private VehicleStoreManager() {
    }

    public static VehicleStore get(MinecraftServer server) {
        if (server == null) {
            return null;
        }
        if (server == cachedServer) {
            VehicleStore store = cachedStore;
            if (store != null) {
                return store;
            }
        }
        ServerLevel overworld = server.overworld();
        if (overworld == null) {
            return null;
        }
        rotateBackupOnce(server, overworld);
        VehicleStore store = overworld.getDataStorage().computeIfAbsent(VehicleStore.TYPE);
        if (store != null) {
            cachedStore = store;
            cachedServer = server;
        }
        return store;
    }

    /**
     * Runs exactly once per server session, before the first {@code computeIfAbsent} can read or
     * later overwrite the file. MC 26.2's {@code SavedDataStorage} resolves the overworld data
     * directory through {@code DimensionType#getStorageFolder(ResourceKey, Path)}, so the file
     * lives at {@code <worldRoot>/dimensions/minecraft/overworld/data/<namespace>/<path>.dat}, not
     * at the pre-26.2 flat {@code <worldRoot>/data/<namespace>/<path>.dat} layout.
     */
    private static void rotateBackupOnce(MinecraftServer server, ServerLevel overworld) {
        if (server == backupServer) {
            return;
        }
        backupServer = server;
        try {
            Path dataFile = resolveStoreFile(server.getWorldPath(LevelResource.ROOT),
                    overworld.dimension());
            new VehicleStoreBackup().rotateOnce(dataFile);
        } catch (RuntimeException exception) {
            LOGGER.warn("event=store.backup_failed path=unresolved error={}",
                    exception.toString());
        }
    }

    /**
     * Resolves {@code vehicles.dat} exactly like MC 26.2's {@code SavedDataStorage}: the dimension
     * storage folder followed by {@code data/<namespace>/<path>.dat}. For the overworld this is
     * {@code <worldRoot>/dimensions/minecraft/overworld/data/flymetothemcoo/vehicles.dat}.
     */
    static Path resolveStoreFile(Path worldRoot, ResourceKey<Level> dimension) {
        return DimensionType.getStorageFolder(dimension, worldRoot)
                .resolve("data")
                .resolve(FlyMeToTheMcoo.MOD_ID)
                .resolve("vehicles.dat");
    }

    /** Drops the cache when the owning server stops so a restarted server cannot reuse it. */
    public static void clear(MinecraftServer server) {
        if (server == null || server == cachedServer) {
            cachedStore = null;
            cachedServer = null;
        }
        if (server == null || server == backupServer) {
            backupServer = null;
        }
    }
}