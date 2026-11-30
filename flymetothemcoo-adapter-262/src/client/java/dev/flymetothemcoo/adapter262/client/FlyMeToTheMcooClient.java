package dev.flymetothemcoo.adapter262.client;

import dev.flymetothemcoo.adapter262.client.render.ProxyModelRenderer;
import dev.flymetothemcoo.core.FlyMeToTheMcoo;
import net.fabricmc.api.ClientModInitializer;
import net.minecraft.client.renderer.entity.EntityRenderers;
import net.minecraft.world.entity.EntityTypes;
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
        EntityRenderers.register(EntityTypes.HAPPY_GHAST, ProxyModelRenderer::new);
        EntityRenderers.register(EntityTypes.MINECART, ProxyModelRenderer::new);
        LOGGER.info("Fly Me to the Mcoo client initialized (G3 proxy placeholder renderer).");
    }
}