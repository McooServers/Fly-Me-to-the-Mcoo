package dev.flymetothemcoo.core;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Function;
import java.util.function.Predicate;

/**
 * Pure-Java client-side mapping from proxy entity network ID to vehicle definition & model file.
 * Replaces hardcoded EntityType-to-model bindings so multiple definitions sharing one vanilla
 * proxy type (e.g., HappyGhast) render distinct models and safely fall back when unbound.
 */
public final class ProxyModelRegistry {
    public record Binding(String definitionId, String modelFile) {
    }

    private final Map<Integer, Binding> bindings = new ConcurrentHashMap<>();

    public void bind(int entityId, String definitionId, String modelFile) {
        if (definitionId == null || definitionId.isBlank()) {
            return;
        }
        String cleanDef = definitionId.trim();
        String cleanFile = modelFile == null ? "" : modelFile.trim();
        bindings.put(entityId, new Binding(cleanDef, cleanFile));
    }

    public boolean unbind(int entityId) {
        return bindings.remove(entityId) != null;
    }

    public void clear() {
        bindings.clear();
    }

    public Optional<Binding> get(int entityId) {
        return Optional.ofNullable(bindings.get(entityId));
    }

    public Optional<String> definitionOf(int entityId) {
        Binding binding = bindings.get(entityId);
        return binding == null ? Optional.empty() : Optional.of(binding.definitionId());
    }

    public boolean isBound(int entityId) {
        return bindings.containsKey(entityId);
    }

    public int size() {
        return bindings.size();
    }

    public Map<Integer, Binding> snapshot() {
        return Collections.unmodifiableMap(new LinkedHashMap<>(bindings));
    }

    /**
     * Resolves a safe model filename for {@code entityId}. Returns {@link Optional#empty()} when
     * unbound, when the filename contains path-traversal tokens, or when the model is not yet
     * available — signaling the renderer to fall back to the vanilla proxy entity.
     */
    public Optional<String> resolveModelFile(
            int entityId,
            Function<String, String> definitionLookup,
            Predicate<String> isModelAvailable) {
        Binding binding = bindings.get(entityId);
        if (binding == null) {
            return Optional.empty();
        }
        String candidate = binding.modelFile();
        if (candidate == null || candidate.isBlank()) {
            candidate = definitionLookup == null ? null : definitionLookup.apply(binding.definitionId());
        }
        if (candidate == null || candidate.isBlank() || !isSafeModelFileName(candidate)) {
            return Optional.empty();
        }
        if (isModelAvailable != null && !isModelAvailable.test(candidate)) {
            return Optional.empty();
        }
        return Optional.of(candidate);
    }

    public static boolean isSafeModelFileName(String file) {
        return file != null
                && !file.isBlank()
                && !file.contains("..")
                && !file.contains("/")
                && !file.contains("\\");
    }
}
