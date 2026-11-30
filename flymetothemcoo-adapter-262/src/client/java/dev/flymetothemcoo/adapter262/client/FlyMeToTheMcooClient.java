package dev.flymetothemcoo.adapter262.client;

import dev.flymetothemcoo.adapter262.client.render.ProxyModelRenderer;
import dev.flymetothemcoo.core.FlyMeToTheMcoo;
import net.fabricmc.api.ClientModInitializer;
import net.minecraft.client.model.geom.ModelLayers;
import net.minecraft.client.renderer.entity.EntityRenderers;
import net.minecraft.client.renderer.entity.HappyGhastRenderer;
import net.minecraft.client.renderer.entity.MinecartRenderer;
import net.minecraft.resources.Identifier;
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
        Identifier bambooModel = Identifier.fromNamespaceAndPath(FlyMeToTheMcoo.MOD_ID,
                "objects/bamboo_hopper.bbmodel");
        EntityRenderers.register(EntityTypes.HAPPY_GHAST, context ->
                new ProxyModelRenderer<>(context, new HappyGhastRenderer(context), bambooModel));
        EntityRenderers.register(EntityTypes.MINECART, context ->
                new ProxyModelRenderer<>(context, new MinecartRenderer(context, ModelLayers.MINECART), bambooModel));
        LOGGER.info("Fly Me to the Mcoo client initialized (G3 .bbmodel proxy renderer).");
    }
}