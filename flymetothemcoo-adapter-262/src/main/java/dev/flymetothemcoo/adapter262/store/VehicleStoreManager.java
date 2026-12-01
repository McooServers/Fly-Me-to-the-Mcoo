package dev.flymetothemcoo.adapter262.store;

import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;

public final class VehicleStoreManager {
    private VehicleStoreManager() {
    }

    public static VehicleStore get(MinecraftServer server) {
        ServerLevel overworld = server.overworld();
        if (overworld == null) {
            return null;
        }
        return overworld.getDataStorage().computeIfAbsent(VehicleStore.TYPE);
    }
}