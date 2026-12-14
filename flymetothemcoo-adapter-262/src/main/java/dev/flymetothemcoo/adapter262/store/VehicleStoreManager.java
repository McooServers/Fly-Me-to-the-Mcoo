package dev.flymetothemcoo.adapter262.store;

import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;

/**
 * Per-server {@link VehicleStore} access point.
 *
 * <p>{@code MinecraftServer#overworld()} and {@code SavedDataStorage#computeIfAbsent} are not
 * free: JFR showed the per-tick call path taking the server profiler thread-local and a linked
 * hash lookup. The store instance is stable for a server's lifetime, so cache it by server
 * identity and clear it on {@code SERVER_STOPPED}.</p>
 */
public final class VehicleStoreManager {
    private static volatile MinecraftServer cachedServer;
    private static volatile VehicleStore cachedStore;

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
        VehicleStore store = overworld.getDataStorage().computeIfAbsent(VehicleStore.TYPE);
        if (store != null) {
            cachedStore = store;
            cachedServer = server;
        }
        return store;
    }

    /** Drops the cache when the owning server stops so a restarted server cannot reuse it. */
    public static void clear(MinecraftServer server) {
        if (server == null || server == cachedServer) {
            cachedStore = null;
            cachedServer = null;
        }
    }
}