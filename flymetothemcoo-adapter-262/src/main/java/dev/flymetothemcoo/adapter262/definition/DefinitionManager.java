package dev.flymetothemcoo.adapter262.definition;

import dev.flymetothemcoo.core.VehicleDefinitionRegistry;
import java.nio.file.Path;
import org.slf4j.Logger;

public final class DefinitionManager {
    private static volatile VehicleDefinitionRegistry current = VehicleDefinitionRegistry.empty();

    private DefinitionManager() {
    }

    public static VehicleDefinitionRegistry current() {
        return current;
    }

    public static synchronized VehicleDefinitionRegistry reload(Path configRoot, Logger logger) {
        VehicleDefinitionRegistry next = DefinitionLoader.loadAll(configRoot, logger);
        current = next;
        logger.info("Vehicle definitions reloaded: {} definition(s), version {}",
                next.size(), next.version());
        return next;
    }

    public static void set(VehicleDefinitionRegistry registry) {
        current = registry;
    }
}