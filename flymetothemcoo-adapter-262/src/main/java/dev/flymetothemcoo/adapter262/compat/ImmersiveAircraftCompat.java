package dev.flymetothemcoo.adapter262.compat;

import dev.flymetothemcoo.core.FlyMeToTheMcoo;
import java.util.Optional;
import net.fabricmc.loader.api.FabricLoader;
import net.fabricmc.loader.api.ModContainer;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * FR-13 coexistence detection for Immersive Aircraft.
 *
 * <p>Both mods derive from the same flight/rendering code paths. Coexistence is allowed but must
 * be announced once at startup so players can check key bindings, avoid two physics systems
 * fighting over one entity, and interpret duplicate vehicle visuals or sounds as expected.</p>
 */
public final class ImmersiveAircraftCompat {
    /** Fabric mod id of Immersive Aircraft. */
    public static final String MOD_ID = "immersive_aircraft";

    private static final Logger LOGGER = LoggerFactory.getLogger(
            FlyMeToTheMcoo.MOD_ID + "/compat");
    private static boolean warned;

    private ImmersiveAircraftCompat() {
    }

    /**
     * Emits a one-time structured WARN when Immersive Aircraft is installed.
     *
     * @return true when the mod is present
     */
    public static synchronized boolean warnIfPresent() {
        Optional<ModContainer> container = FabricLoader.getInstance().getModContainer(MOD_ID);
        if (container.isEmpty()) {
            return false;
        }
        if (warned) {
            return true;
        }
        warned = true;
        String version = container.get().getMetadata().getVersion().getFriendlyString();
        LOGGER.warn(warningMessage(version));
        return true;
    }

    static String warningMessage(String version) {
        return "event=compat.immersive_aircraft_detected version=" + (version == null ? "unknown"
                : version) + " action=continue; Immersive Aircraft and Fly Me to the Mcoo share "
                + "flight controls, physics and world vehicle rendering code paths. Check key "
                + "bindings for conflicts, never run two physics controllers on the same entity, "
                + "and treat duplicate visuals or sounds as a known coexistence boundary.";
    }
}
