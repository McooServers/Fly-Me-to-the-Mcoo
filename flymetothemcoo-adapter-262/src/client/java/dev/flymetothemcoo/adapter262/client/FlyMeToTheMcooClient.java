package dev.flymetothemcoo.adapter262.client;

import dev.flymetothemcoo.adapter262.client.gui.VehiclePreviewScreen;
import dev.flymetothemcoo.adapter262.client.gui.preview.ModelPreviewPipRenderer;
import dev.flymetothemcoo.adapter262.client.render.ProxyModelRenderer;
import dev.flymetothemcoo.core.FlyMeToTheMcoo;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.command.v2.ClientCommands;
import net.fabricmc.fabric.api.client.command.v2.ClientCommandRegistrationCallback;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.rendering.v1.PictureInPictureRendererRegistry;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.geom.ModelLayers;
import net.minecraft.client.renderer.entity.EntityRenderers;
import net.minecraft.client.renderer.entity.HappyGhastRenderer;
import net.minecraft.client.renderer.entity.MinecartRenderer;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.EntityTypes;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Client entrypoint: renderer replacement and the G3 HiOre preview screen.
 */
public final class FlyMeToTheMcooClient implements ClientModInitializer {
    private static final Logger LOGGER = LoggerFactory.getLogger(FlyMeToTheMcoo.MOD_ID + "/client");
    private static boolean autoPreviewOpened;

    @Override
    public void onInitializeClient() {
        Identifier bambooModel = Identifier.fromNamespaceAndPath(FlyMeToTheMcoo.MOD_ID,
                "objects/bamboo_hopper.bbmodel");
        Identifier biplaneModel = Identifier.fromNamespaceAndPath(FlyMeToTheMcoo.MOD_ID,
                "objects/biplane.bbmodel");
        EntityRenderers.register(EntityTypes.HAPPY_GHAST, context ->
                new ProxyModelRenderer<>(context, new HappyGhastRenderer(context), bambooModel));
        EntityRenderers.register(EntityTypes.MINECART, context ->
                new ProxyModelRenderer<>(context, new MinecartRenderer(context, ModelLayers.MINECART), biplaneModel));

        PictureInPictureRendererRegistry.register(context -> new ModelPreviewPipRenderer());

        ClientCommandRegistrationCallback.EVENT.register((dispatcher, registryAccess) ->
                dispatcher.register(ClientCommands.literal(FlyMeToTheMcoo.MOD_ID)
                        .then(ClientCommands.literal("preview")
                                .executes(context -> openPreview(Minecraft.getInstance(),
                                        bambooModel, "Bamboo Hopper"))
                                .then(ClientCommands.literal("biplane").executes(context ->
                                        openPreview(Minecraft.getInstance(), biplaneModel,
                                                "Biplane"))))));

        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            if (Boolean.getBoolean("flymetothemcoo.preview")
                    && !autoPreviewOpened
                    && client.player != null
                    && client.gui.screen() == null) {
                autoPreviewOpened = true;
                boolean biplane = "biplane".equals(
                        System.getProperty("flymetothemcoo.preview.model"));
                client.gui.setScreen(new VehiclePreviewScreen(
                        biplane ? biplaneModel : bambooModel,
                        biplane ? "Biplane" : "Bamboo Hopper"));
            }
        });

        LOGGER.info("Fly Me to the Mcoo client initialized (G3 BBModel + HiOre OreModelPreview).");
    }

    private static int openPreview(Minecraft client, Identifier modelId, String title) {
        if (client.player == null || client.level == null) {
            return 0;
        }
        client.gui.setScreen(new VehiclePreviewScreen(modelId, title));
        return 1;
    }
}