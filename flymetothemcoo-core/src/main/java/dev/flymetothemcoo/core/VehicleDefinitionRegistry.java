package dev.flymetothemcoo.core;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;

public final class VehicleDefinitionRegistry {
    private final Map<String, VehicleDefinition> definitions;
    private final long version;

    public VehicleDefinitionRegistry(Map<String, VehicleDefinition> definitions, long version) {
        this.definitions = Collections.unmodifiableMap(new LinkedHashMap<>(definitions));
        this.version = version;
    }

    public static VehicleDefinitionRegistry empty() {
        return new VehicleDefinitionRegistry(Map.of(), 0L);
    }

    public Optional<VehicleDefinition> get(String id) {
        return Optional.ofNullable(definitions.get(id));
    }

    public Map<String, VehicleDefinition> all() {
        return definitions;
    }

    public long version() {
        return version;
    }

    public boolean contains(String id) {
        return definitions.containsKey(id);
    }

    public int size() {
        return definitions.size();
    }
}