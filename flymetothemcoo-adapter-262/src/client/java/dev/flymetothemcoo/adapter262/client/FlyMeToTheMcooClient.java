package dev.flymetothemcoo.adapter262.client;

import com.mojang.brigadier.arguments.StringArgumentType;
import dev.flymetothemcoo.adapter262.DevHooks;
import dev.flymetothemcoo.adapter262.VehicleNetworking;
import dev.flymetothemcoo.adapter262.client.camera.MouseFlight;
import dev.flymetothemcoo.adapter262.client.config.ClientSettings;
import dev.flymetothemcoo.adapter262.client.gui.preview.ModelPreviewPipRenderer;
import dev.flymetothemcoo.adapter262.client.hiore.HiOreSupport;
import dev.flymetothemcoo.adapter262.client.hud.VehicleHud;
import dev.flymetothemcoo.adapter262.client.hud.VehicleHudState;
import dev.flymetothemcoo.adapter262.client.input.VehicleInputSender;
import dev.flymetothemcoo.adapter262.client.net.ClientGuiState;
import dev.flymetothemcoo.adapter262.client.net.T5TrafficProbe;
import dev.flymetothemcoo.adapter262.client.render.ProxyModelRenderer;
import dev.flymetothemcoo.adapter262.client.state.ClientProxyStateRegistry;
import dev.flymetothemcoo.adapter262.proxy.ProxyClientHooks;
import dev.flymetothemcoo.core.FlyMeToTheMcoo;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.command.v2.ClientCommandRegistrationCallback;
import net.fabricmc.fabric.api.client.command.v2.ClientCommands;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.client.rendering.v1.PictureInPictureRendererRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.debug.DebugScreenEntries;
import net.minecraft.client.gui.components.debug.DebugScreenEntryStatus;
import net.minecraft.client.model.geom.ModelLayers;
import net.minecraft.client.renderer.entity.EntityRenderers;
import net.minecraft.client.renderer.entity.HappyGhastRenderer;
import net.minecraft.client.renderer.entity.MinecartRenderer;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.EntityTypes;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Client entrypoint: renderer replacement, IA camera/MouseFlight, HUD, and HiOre preview screen.
 */
public final class FlyMeToTheMcooClient implements ClientModInitializer {
    private static final Logger LOGGER = LoggerFactory.getLogger(FlyMeToTheMcoo.MOD_ID + "/client");
    private static boolean autoPreviewOpened;
    private static boolean autoGarageOpened;
    private static boolean demoGarageOpened;

    @Override
    public void onInitializeClient() {
        ClientSettings.load();
        EntityRenderers.register(EntityTypes.HAPPY_GHAST, context ->
                new ProxyModelRenderer<>(context, new HappyGhastRenderer(context)));
        EntityRenderers.register(EntityTypes.MINECART, context ->
                new ProxyModelRenderer<>(context, new MinecartRenderer(context, ModelLayers.MINECART)));

        if (HiOreSupport.isAvailable()) {
            PictureInPictureRendererRegistry.register(context -> new ModelPreviewPipRenderer());
            HiOreSupport.registerModSwitcher();
            HiOreSupport.registerVerificationProbes();
        }

        MouseFlight.init();
        ProxyClientHooks.setSuppressSeatYawRotation((proxy, passenger) ->
                passenger.level().isClientSide()
                        && passenger == Minecraft.getInstance().player
                        && MouseFlight.isEnabledFor(proxy));

        ClientProxyStateRegistry.register();
        ClientPlayNetworking.registerGlobalReceiver(VehicleNetworking.HudPayload.TYPE,
                (payload, context) -> context.client().execute(() -> {
                    T5TrafficProbe.onHudReceived();
                    VehicleHudState.accept(payload);
                }));
        HudElementRegistry.addLast(
                Identifier.fromNamespaceAndPath(FlyMeToTheMcoo.MOD_ID, "vehicle_hud"),
                new VehicleHud());
        ClientTickEvents.END_CLIENT_TICK.register(MouseFlight::tick);
        ClientTickEvents.END_CLIENT_TICK.register(
                dev.flymetothemcoo.adapter262.client.camera.T3VerificationProbe::tick);
        ClientTickEvents.END_CLIENT_TICK.register(
                dev.flymetothemcoo.adapter262.client.render.T1VerificationProbe::tick);
        ClientTickEvents.END_CLIENT_TICK.register(
                dev.flymetothemcoo.adapter262.client.render.T2VerificationProbe::tick);
        ClientTickEvents.END_CLIENT_TICK.register(
                dev.flymetothemcoo.adapter262.client.render.Phase3VerificationProbe::tick);
        ClientTickEvents.END_CLIENT_TICK.register(VehicleInputSender::tick);
        ClientTickEvents.END_CLIENT_TICK.register(T5TrafficProbe::tick);
        ClientGuiState.register();

        Identifier bambooModel = Identifier.fromNamespaceAndPath(FlyMeToTheMcoo.MOD_ID,
                "objects/bamboo_hopper.bbmodel");
        Identifier biplaneModel = Identifier.fromNamespaceAndPath(FlyMeToTheMcoo.MOD_ID,
                "objects/biplane.bbmodel");
        ClientCommandRegistrationCallback.EVENT.register((dispatcher, registryAccess) -> {
            var root = ClientCommands.literal(FlyMeToTheMcoo.MOD_ID)
                    .then(ClientCommands.literal("garage").executes(context ->
                            HiOreSupport.openGarageFromCommand(Minecraft.getInstance())))
                    .then(ClientCommands.literal("mouseflight")
                            .executes(context -> setMouseFlight("toggle"))
                            .then(ClientCommands.argument("mode", StringArgumentType.word())
                                    .executes(context -> setMouseFlight(
                                            StringArgumentType.getString(context, "mode")))))
                    .then(ClientCommands.literal("hud")
                            .then(ClientCommands.literal("topleft").executes(context ->
                                    setHudCorner(VehicleHudState.Corner.TOP_LEFT)))
                            .then(ClientCommands.literal("topright").executes(context ->
                                    setHudCorner(VehicleHudState.Corner.TOP_RIGHT)))
                            .then(ClientCommands.literal("bottomleft").executes(context ->
                                    setHudCorner(VehicleHudState.Corner.BOTTOM_LEFT)))
                            .then(ClientCommands.literal("bottomright").executes(context ->
                                    setHudCorner(VehicleHudState.Corner.BOTTOM_RIGHT)))
                            .then(ClientCommands.literal("off").executes(context ->
                                    setHudCorner(VehicleHudState.Corner.OFF))));
            if (DevHooks.enabled()) {
                root.then(ClientCommands.literal("preview")
                                .executes(context -> HiOreSupport.openPreview(Minecraft.getInstance(),
                                        bambooModel, "Bamboo Hopper"))
                                .then(ClientCommands.literal("biplane").executes(context ->
                                        HiOreSupport.openPreview(Minecraft.getInstance(),
                                                biplaneModel, "Biplane"))))
                        .then(ClientCommands.literal("camera")
                                .then(ClientCommands.literal("first").executes(context ->
                                        setCamera(CameraType.FIRST_PERSON)))
                                .then(ClientCommands.literal("third").executes(context ->
                                        setCamera(CameraType.THIRD_PERSON_BACK)))
                                .then(ClientCommands.literal("front").executes(context ->
                                        setCamera(CameraType.THIRD_PERSON_FRONT))))
                        .then(ClientCommands.literal("hitbox")
                                .then(ClientCommands.literal("on").executes(context ->
                                        setHitbox(true)))
                                .then(ClientCommands.literal("off").executes(context ->
                                        setHitbox(false))));
            }
            dispatcher.register(root);
        });

        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            if (DevHooks.flag("flymetothemcoo.preview")
                    && !autoPreviewOpened
                    && client.player != null
                    && client.gui.screen() == null) {
                autoPreviewOpened = true;
                boolean biplane = "biplane".equals(
                        System.getProperty("flymetothemcoo.preview.model"));
                HiOreSupport.openPreview(client, biplane ? biplaneModel : bambooModel,
                        biplane ? "Biplane" : "Bamboo Hopper");
            }
        });

        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            if (DevHooks.flag("flymetothemcoo.garage")
                    && !autoGarageOpened
                    && client.player != null
                    && client.gui.screen() == null
                    && ClientGuiState.requestOpen(client)) {
                autoGarageOpened = true;
            }
        });

        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            if (DevHooks.flag("flymetothemcoo.garage.demo") && !demoGarageOpened
                    && client.gui.screen() instanceof net.minecraft.client.gui.screens.TitleScreen) {
                demoGarageOpened = true;
                HiOreSupport.openDemoGarage(client);
            }
        });
        ClientTickEvents.END_CLIENT_TICK.register(
                dev.flymetothemcoo.adapter262.client.net.GuiAutoPilot::tick);
        ClientTickEvents.END_CLIENT_TICK.register(
                dev.flymetothemcoo.adapter262.client.net.Phase4AAutopilot::tick);

        if (!HiOreSupport.isAvailable()) {
            LOGGER.warn("HiOre not detected: Garage/3D preview GUI disabled; driving, HUD and world "
                    + "vehicle rendering remain active.");
        }
        LOGGER.info("Fly Me to the Mcoo client initialized (IA camera/MouseFlight + BBModel).");
    }

    private static int setHudCorner(VehicleHudState.Corner corner) {
        VehicleHudState.setCorner(corner);
        return 1;
    }

    private static int setMouseFlight(String mode) {
        Minecraft client = Minecraft.getInstance();
        boolean next = switch (mode) {
            case "on" -> true;
            case "off" -> false;
            default -> !MouseFlight.isEnabled();
        };
        MouseFlight.forceSetEnabled(client, next);
        if (client.player != null) {
            client.player.sendOverlayMessage(Component.literal(
                    "MouseFlight -> " + (MouseFlight.isEnabled() ? "ON" : "OFF")));
        }
        LOGGER.info("[t3] mouseflight={} targetYaw={} targetPitch={}",
                MouseFlight.isEnabled(), MouseFlight.targetYaw(), MouseFlight.targetPitch());
        return 1;
    }

    private static int setCamera(CameraType type) {
        Minecraft client = Minecraft.getInstance();
        client.options.setCameraType(type);
        var camera = client.gameRenderer.mainCamera();
        var pos = camera.position();
        LOGGER.info("[t3] camera={} pos=({},{},{}) yaw={} pitch={}",
                type, String.format(java.util.Locale.ROOT, "%.2f", pos.x),
                String.format(java.util.Locale.ROOT, "%.2f", pos.y),
                String.format(java.util.Locale.ROOT, "%.2f", pos.z),
                camera.yRot(), camera.xRot());
        return 1;
    }

    private static int setHitbox(boolean on) {
        Minecraft client = Minecraft.getInstance();
        client.debugEntries.setStatus(DebugScreenEntries.ENTITY_HITBOXES,
                on ? DebugScreenEntryStatus.ALWAYS_ON : DebugScreenEntryStatus.NEVER);
        LOGGER.info("[t3] entity_hitboxes={}", on);
        return 1;
    }
}
