package dev.flymetothemcoo.core.pack;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * Pure-Java delta calculator comparing server pack assets against client-cached SHA-256 hashes.
 * v3 is content-addressed: assets are deduplicated strictly by SHA-256 across definitions and kinds.
 */
public final class AssetDiff {
    private AssetDiff() {
    }

    public static List<PackAssetRef> computeMissing(Collection<PackAssetRef> serverAssets,
                                                    Set<String> clientKnownHashes) {
        if (serverAssets == null || serverAssets.isEmpty()) {
            return List.of();
        }
        Set<String> known = clientKnownHashes == null ? Set.of() : clientKnownHashes;
        Set<String> queuedHashes = new LinkedHashSet<>();
        List<PackAssetRef> missing = new ArrayList<>();
        for (PackAssetRef ref : serverAssets) {
            if (ref == null || known.contains(ref.sha256()) || !queuedHashes.add(ref.sha256())) {
                continue;
            }
            missing.add(ref);
        }
        return Collections.unmodifiableList(missing);
    }

    /**
     * Hash-only variant used by the v3 content-addressed scheduler.
     */
    public static List<AssetIndexEntry> computeMissingUnique(Collection<AssetIndexEntry> index,
                                                             Set<String> clientKnownHashes) {
        if (index == null || index.isEmpty()) {
            return List.of();
        }
        Set<String> known = clientKnownHashes == null ? Set.of() : clientKnownHashes;
        List<AssetIndexEntry> missing = new ArrayList<>();
        for (AssetIndexEntry entry : index) {
            if (entry != null && !known.contains(entry.sha256())) {
                missing.add(entry);
            }
        }
        return Collections.unmodifiableList(missing);
    }

    public static Set<String> computeRemovedDefinitions(Set<String> previousIds, Set<String> nextIds) {
        if (previousIds == null || previousIds.isEmpty()) {
            return Set.of();
        }
        Set<String> next = nextIds == null ? Set.of() : nextIds;
        Set<String> removed = new LinkedHashSet<>();
        for (String id : previousIds) {
            if (!next.contains(id)) {
                removed.add(id);
            }
        }
        return Collections.unmodifiableSet(removed);
    }
}
