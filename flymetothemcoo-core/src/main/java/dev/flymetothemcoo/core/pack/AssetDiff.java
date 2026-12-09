package dev.flymetothemcoo.core.pack;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * Pure-Java delta calculator comparing server pack assets against client-cached SHA-256 hashes.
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
        Set<String> queuedKeys = new LinkedHashSet<>();
        List<PackAssetRef> missing = new ArrayList<>();
        for (PackAssetRef ref : serverAssets) {
            if (ref == null || known.contains(ref.sha256())) {
                continue;
            }
            String dedupKey = ref.kind() + "|" + ref.fileName() + "|" + ref.sha256();
            if (queuedKeys.add(dedupKey)) {
                missing.add(ref);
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
