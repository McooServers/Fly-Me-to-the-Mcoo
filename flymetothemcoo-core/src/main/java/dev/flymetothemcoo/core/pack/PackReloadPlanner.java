package dev.flymetothemcoo.core.pack;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;

/**
 * Single-pack isolated atomic snapshot merger for hot reload. A corrupt or invalid pack preserves
 * its previous valid snapshot (or is skipped on initial load) while valid sibling packs update
 * atomically. Deleted packs have their definition IDs reported in {@code removedDefIds}.
 */
public final class PackReloadPlanner {
    private PackReloadPlanner() {
    }

    public record EntryResult<T>(String sourceKey, String definitionId, T value, String error) {
        public static <T> EntryResult<T> success(String sourceKey, String definitionId, T value) {
            return new EntryResult<>(sourceKey, definitionId, value, null);
        }

        public static <T> EntryResult<T> failure(String sourceKey, String error) {
            return new EntryResult<>(sourceKey, null, null, error);
        }

        public boolean succeeded() {
            return value != null && error == null;
        }
    }

    public record PlanResult<T>(
            Map<String, T> nextBySource,
            Map<String, T> nextByDefId,
            Set<String> removedDefIds,
            List<String> errors) {
    }

    public static <T> PlanResult<T> merge(Map<String, T> previousBySource,
                                            Function<T, String> idExtractor,
                                            List<EntryResult<T>> scanned) {
        Map<String, T> prevSources = previousBySource == null ? Map.of() : previousBySource;
        Map<String, T> nextBySource = new LinkedHashMap<>();
        Map<String, String> defOwnerBySource = new LinkedHashMap<>();
        List<String> errors = new ArrayList<>();

        for (EntryResult<T> entry : scanned) {
            String sourceKey = entry.sourceKey();
            T previous = prevSources.get(sourceKey);
            if (!entry.succeeded()) {
                errors.add(sourceKey + ": " + entry.error());
                preservePrevious(sourceKey, previous, idExtractor, nextBySource, defOwnerBySource);
                continue;
            }
            String defId = idExtractor.apply(entry.value());
            String existingOwner = defOwnerBySource.get(defId);
            if (existingOwner != null && !existingOwner.equals(sourceKey)) {
                errors.add("event=pack.reject reason=duplicate_definition_id id=" + defId
                        + " owner=" + existingOwner + " conflict=" + sourceKey);
                preservePrevious(sourceKey, previous, idExtractor, nextBySource, defOwnerBySource);
                continue;
            }
            nextBySource.put(sourceKey, entry.value());
            defOwnerBySource.put(defId, sourceKey);
        }

        Map<String, T> nextByDefId = new LinkedHashMap<>();
        for (T value : nextBySource.values()) {
            nextByDefId.put(idExtractor.apply(value), value);
        }

        Set<String> previousDefIds = new LinkedHashSet<>();
        for (T prevValue : prevSources.values()) {
            previousDefIds.add(idExtractor.apply(prevValue));
        }
        Set<String> removedDefIds = AssetDiff.computeRemovedDefinitions(previousDefIds, nextByDefId.keySet());

        return new PlanResult<>(
                Collections.unmodifiableMap(nextBySource),
                Collections.unmodifiableMap(nextByDefId),
                removedDefIds,
                Collections.unmodifiableList(errors));
    }

    private static <T> void preservePrevious(String sourceKey, T previous,
                                             Function<T, String> idExtractor,
                                             Map<String, T> nextBySource,
                                             Map<String, String> defOwnerBySource) {
        if (previous == null) {
            return;
        }
        String prevDefId = idExtractor.apply(previous);
        if (!defOwnerBySource.containsKey(prevDefId)) {
            nextBySource.put(sourceKey, previous);
            defOwnerBySource.put(prevDefId, sourceKey);
        }
    }
}
