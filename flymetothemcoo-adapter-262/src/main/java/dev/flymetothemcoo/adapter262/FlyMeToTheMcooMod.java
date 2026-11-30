package dev.flymetothemcoo.adapter262;

import dev.flymetothemcoo.core.FlyMeToTheMcoo;
import net.fabricmc.api.ModInitializer;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Common entrypoint. G1 deliberately registers no registry entries; vehicles will use vanilla
 * proxy entities and custom payloads only.
 */
public final class FlyMeToTheMcooMod implements ModInitializer {
    private static final Logger LOGGER = LoggerFactory.getLogger(FlyMeToTheMcoo.MOD_ID);

    @Override
    public void onInitialize() {
        LOGGER.info("Fly Me to the Mcoo protocol {} initialized (G1 skeleton, no registry entries).",
                FlyMeToTheMcoo.PROTOCOL_VERSION);
    }
}