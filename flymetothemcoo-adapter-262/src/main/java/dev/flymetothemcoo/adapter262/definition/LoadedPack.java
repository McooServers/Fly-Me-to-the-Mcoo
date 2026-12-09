package dev.flymetothemcoo.adapter262.definition;

import dev.flymetothemcoo.core.VehicleDefinition;
import dev.flymetothemcoo.core.pack.PackAssetRef;
import java.util.List;

/**
 * Loaded vehicle pack snapshot paired with its verified binary assets and SHA-256 hashes.
 */
public record LoadedPack(
        String sourceKey,
        VehicleDefinition definition,
        List<PackAssetData> assets) {

    public LoadedPack {
        assets = assets == null ? List.of() : List.copyOf(assets);
    }

    public record PackAssetData(PackAssetRef ref, byte[] bytes) {
    }
}
