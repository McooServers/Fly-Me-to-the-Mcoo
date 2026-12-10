package dev.flymetothemcoo.core.pack;

import dev.flymetothemcoo.core.PlayerProfile;
import dev.flymetothemcoo.core.VehicleInstance;
import java.util.Collection;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.Set;
import java.util.UUID;

/**
 * D13 pure-Java cleanup helper: identifies owned vehicle instances and clears player craft slots,
 * unlocks, and favorites for definitions removed on reload without refunding materials.
 */
public final class PackCleanupPlan {
    private PackCleanupPlan() {
    }

    public record Result(
            Set<UUID> instanceIdsToRemove,
            int craftSlotsCleared,
            int unlocksRevoked,
            int favoritesCleared) {
    }

    public static Result purgeRemovedDefinitions(Set<String> removedDefIds,
                                               Collection<VehicleInstance> instances,
                                               Collection<PlayerProfile> profiles) {
        if (removedDefIds == null || removedDefIds.isEmpty()) {
            return new Result(Set.of(), 0, 0, 0);
        }
        Set<UUID> toRemove = new LinkedHashSet<>();
        if (instances != null) {
            for (VehicleInstance instance : instances) {
                if (removedDefIds.contains(instance.definitionId())) {
                    toRemove.add(instance.instanceId());
                }
            }
        }
        int craftSlotsCleared = 0;
        int unlocksRevoked = 0;
        int favoritesCleared = 0;
        if (profiles != null) {
            for (PlayerProfile profile : profiles) {
                for (String defId : removedDefIds) {
                    boolean hadCraft = !profile.submitted(defId).isEmpty();
                    boolean hadUnlock = profile.isUnlocked(defId);
                    boolean hadFavorite = profile.isFavorite(defId);
                    if (profile.removeDefinition(defId)) {
                        if (hadCraft) {
                            craftSlotsCleared++;
                        }
                        if (hadUnlock) {
                            unlocksRevoked++;
                        }
                        if (hadFavorite) {
                            favoritesCleared++;
                        }
                    }
                }
            }
        }
        return new Result(Collections.unmodifiableSet(toRemove), craftSlotsCleared,
                unlocksRevoked, favoritesCleared);
    }
}