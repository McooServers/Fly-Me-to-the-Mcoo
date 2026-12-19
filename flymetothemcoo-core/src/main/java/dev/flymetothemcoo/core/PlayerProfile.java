package dev.flymetothemcoo.core;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

public final class PlayerProfile {
    private final UUID playerId;
    private final Set<String> unlocked = new LinkedHashSet<>();
    private final Map<String, Map<String, Integer>> craftSlots = new LinkedHashMap<>();
    private final Set<String> submittedDefinitions = new LinkedHashSet<>();
    private final Set<String> favorites = new LinkedHashSet<>();

    public PlayerProfile(UUID playerId) {
        this.playerId = playerId;
    }

    public UUID playerId() {
        return playerId;
    }

    public boolean isUnlocked(String definitionId) {
        return unlocked.contains(definitionId);
    }

    public void unlock(String definitionId) {
        unlocked.add(definitionId);
    }

    public Set<String> unlocked() {
        return Collections.unmodifiableSet(unlocked);
    }

    public boolean isFavorite(String definitionId) {
        return favorites.contains(definitionId);
    }

    public void setFavorite(String definitionId, boolean favorite) {
        if (definitionId == null || definitionId.isBlank()) {
            return;
        }
        if (favorite) {
            favorites.add(definitionId);
        } else {
            favorites.remove(definitionId);
        }
    }

    public boolean toggleFavorite(String definitionId) {
        if (definitionId == null || definitionId.isBlank()) {
            return false;
        }
        if (!favorites.remove(definitionId)) {
            favorites.add(definitionId);
            return true;
        }
        return false;
    }

    public Set<String> favorites() {
        return Collections.unmodifiableSet(favorites);
    }

    public Map<String, Integer> submitted(String definitionId) {
        return Collections.unmodifiableMap(craftSlots.getOrDefault(definitionId, Map.of()));
    }

    /**
     * True when the definition has a completed material submission.
     *
     * <p>Two representations are equivalent: the current quantity table ({@code craft}) and the
     * legacy/external definition-level set ({@code submittedCraft}). The latter carries no item
     * quantities because the old format had already deducted the materials.</p>
     */
    public boolean isSubmitted(String definitionId) {
        if (submittedDefinitions.contains(definitionId)) {
            return true;
        }
        Map<String, Integer> slot = craftSlots.get(definitionId);
        return slot != null && !slot.isEmpty();
    }

    /** True when only the definition-level legacy set carries the submission. */
    public boolean hasDefinitionLevelSubmission(String definitionId) {
        return submittedDefinitions.contains(definitionId);
    }

    /** Records a definition-level submission without material quantities (legacy v3 format). */
    public void markSubmitted(String definitionId) {
        if (definitionId == null || definitionId.isBlank()) {
            return;
        }
        submittedDefinitions.add(definitionId);
    }

    /** Definition-level submissions loaded from or written to {@code submittedCraft}. */
    public Set<String> submittedDefinitions() {
        return Collections.unmodifiableSet(submittedDefinitions);
    }

    public int submittedCount(String definitionId, String itemId) {
        Map<String, Integer> slot = craftSlots.get(definitionId);
        return slot == null ? 0 : slot.getOrDefault(itemId, 0);
    }

    public void addSubmitted(String definitionId, String itemId, int count) {
        craftSlots.computeIfAbsent(definitionId, key -> new LinkedHashMap<>())
                .merge(itemId, count, Integer::sum);
    }

    public void setSubmitted(String definitionId, String itemId, int count) {
        if (count <= 0) {
            Map<String, Integer> slot = craftSlots.get(definitionId);
            if (slot != null) {
                slot.remove(itemId);
            }
            return;
        }
        craftSlots.computeIfAbsent(definitionId, key -> new LinkedHashMap<>()).put(itemId, count);
    }

    public void clearCraftSlot(String definitionId) {
        craftSlots.remove(definitionId);
        submittedDefinitions.remove(definitionId);
    }

    public boolean removeDefinition(String definitionId) {
        if (definitionId == null) {
            return false;
        }
        boolean removedUnlock = unlocked.remove(definitionId);
        boolean removedCraft = craftSlots.remove(definitionId) != null;
        boolean removedSubmitted = submittedDefinitions.remove(definitionId);
        boolean removedFavorite = favorites.remove(definitionId);
        return removedUnlock || removedCraft || removedSubmitted || removedFavorite;
    }

    public Map<String, Map<String, Integer>> craftSlots() {
        Map<String, Map<String, Integer>> copy = new LinkedHashMap<>();
        craftSlots.forEach((definitionId, slot) ->
                copy.put(definitionId, Collections.unmodifiableMap(new LinkedHashMap<>(slot))));
        return Collections.unmodifiableMap(copy);
    }
}