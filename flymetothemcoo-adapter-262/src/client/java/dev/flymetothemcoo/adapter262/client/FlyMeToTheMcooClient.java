package dev.flymetothemcoo.adapter262.client;

import dev.flymetothemcoo.core.FlyMeToTheMcoo;
import net.fabricmc.api.ClientModInitializer;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Client entrypoint. G1 only proves that the client source set loads; GUI, rendering, and HUD
 * arrive in later gates.
 */
public final class FlyMeToTheMcooClient implements ClientModInitializer {
    private static final Logger LOGGER = LoggerFactory.getLogger(FlyMeToTheMcoo.MOD_ID + "/client");

    @Override
    public void onInitializeClient() {
        LOGGER.info("Fly Me to the Mcoo client initialized (G1 skeleton).");
    }
}