package dev.flymetothemcoo.adapter262.client.camera;

import com.mojang.blaze3d.platform.InputConstants;
import dev.flymetothemcoo.adapter262.VehicleNetworking.ProxyConfigPayload;
import dev.flymetothemcoo.adapter262.client.config.ClientSettings;
import dev.flymetothemcoo.adapter262.client.state.ClientProxyStateRegistry;
import dev.flymetothemcoo.adapter262.client.state.ClientProxyStateRegistry.ClientProxyState;
import dev.flymetothemcoo.core.FlyMeToTheMcoo;
import dev.flymetothemcoo.core.ProxyTags;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
import net.minecraft.client.Camera;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;
import org.lwjgl.glfw.GLFW;

/**
 * Mouse steering and free-look camera mode ported from ImmersiveAircraft 26.2 {@code MouseFlight}
 * (GPL-3.0) and adapted to vanilla proxy entities.
 */
public final class MouseFlight {
    public static final float CROSSHAIR_HEIGHT = 0.33f;

    private static final float STEERING_ANGLE = 20.0f;
    private static final float LOOK_AHEAD_TICKS = 8.0f;
    private static final KeyMapping.Category CATEGORY = KeyMapping.Category.register(
            Identifier.fromNamespaceAndPath(FlyMeToTheMcoo.MOD_ID, "controls"));

    public static final KeyMapping MOUSE_CONTROL_KEY = KeyMappingHelper.registerKeyMapping(new KeyMapping(
            "key.flymetothemcoo.mouse_control",
            InputConstants.Type.KEYSYM,
            GLFW.GLFW_KEY_M,
            CATEGORY));
    public static final KeyMapping FREE_LOOK_KEY = KeyMappingHelper.registerKeyMapping(new KeyMapping(
            "key.flymetothemcoo.free_look",
            InputConstants.Type.KEYSYM,
            GLFW.GLFW_KEY_LEFT_ALT,
            CATEGORY));

    private static Entity activeProxy;
    private static boolean enabled;
    private static boolean freeLooking;
    private static boolean disabledByUser;
    private static boolean defaultApplied;
    private static float targetYaw;
    private static float targetPitch;

    private MouseFlight() {
    }

    public static void init() {
        // Ensures keybindings register during client initialization.
    }

    public static void tick(Minecraft client) {
        LocalPlayer player = client.player;
        Entity current = player != null && isOwnedOrActiveProxy(player.getRootVehicle())
                ? player.getRootVehicle()
                : null;

        if (current != activeProxy) {
            if (enabled && player != null && activeProxy != null && player.getRootVehicle() == activeProxy) {
                setEnabled(client, player, false);
            }
            enabled = false;
            freeLooking = false;
            activeProxy = current;
            disabledByUser = false;
            defaultApplied = false;
        }

        boolean acceptsInput = client.gui.screen() == null && client.isWindowActive();
        while (MOUSE_CONTROL_KEY.consumeClick()) {
            if (activeProxy == null || player == null || !acceptsInput) {
                continue;
            }
            setEnabled(client, player, !enabled);
            disabledByUser = !enabled;
            defaultApplied = true;
            player.sendOverlayMessage(Component.literal(enabled
                    ? "Mouse Flight: ON (hold " + FREE_LOOK_KEY.getTranslatedKeyMessage().getString() + " for Free Look)"
                    : "Mouse Flight: OFF"));
        }

        // Apply the local default first, then the pack's mouse_flight.enabled_by_default.
        if (player != null && activeProxy != null && !defaultApplied) {
            ClientProxyState state = ClientProxyStateRegistry.get(activeProxy);
            if (state != null && state.config != null) {
                defaultApplied = true;
                if ((ClientSettings.get().mouseFlightDefault() || state.config.mouseFlightEnabled())
                        && !disabledByUser) {
                    setEnabled(client, player, true);
                }
            }
        }

        if (!enabled || player == null || activeProxy == null || !acceptsInput) {
            return;
        }

        boolean looking = FREE_LOOK_KEY.isDown();
        if (freeLooking && !looking) {
            setView(player, targetYaw, targetPitch);
        }

        freeLooking = looking;
        if (!freeLooking) {
            targetYaw = player.getYRot();
            targetPitch = player.getXRot();
        }
    }

    public static void setEnabled(Minecraft client, LocalPlayer player, boolean value) {
        if (player == null || activeProxy == null) {
            enabled = false;
            freeLooking = false;
            return;
        }
        if (enabled == value) {
            return;
        }
        enabled = value;
        freeLooking = false;

        Camera camera = client.gameRenderer.mainCamera();
        float tickDelta = camera.getCameraEntityPartialTicks(client.getDeltaTracker());
        ClientProxyState state = ClientProxyStateRegistry.get(activeProxy);
        float proxyYaw = state != null ? state.yaw(tickDelta) : activeProxy.getViewYRot(tickDelta);
        float proxyPitch = state != null ? state.pitch(tickDelta) : activeProxy.getViewXRot(tickDelta);
        float yawOffset = proxyYaw - activeProxy.getYRot();
        float pitchOffset = client.options.getCameraType().isFirstPerson() ? proxyPitch : 0.0f;
        float viewOffset = getCameraPitchOffset(camera, tickDelta);
        if (client.options.getCameraType().isMirrored()) {
            viewOffset = -viewOffset;
        }
        float sign = enabled ? 1.0f : -1.0f;
        setView(player, player.getYRot() + sign * yawOffset, player.getXRot() + sign * (pitchOffset - viewOffset));

        targetYaw = player.getYRot();
        targetPitch = player.getXRot();
    }

    public static void forceSetEnabled(Minecraft client, boolean value) {
        LocalPlayer player = client.player;
        if (player == null) {
            enabled = false;
            return;
        }
        activeProxy = isOwnedOrActiveProxy(player.getRootVehicle()) ? player.getRootVehicle() : null;
        disabledByUser = value ? false : disabledByUser;
        defaultApplied = true;
        if (activeProxy != null) {
            setEnabled(client, player, value);
        } else {
            enabled = false;
        }
    }

    private static void setView(LocalPlayer player, float yaw, float pitch) {
        player.setYRot(yaw);
        player.yRotO = yaw;
        player.setXRot(Mth.clamp(pitch, -90.0f, 90.0f));
        player.xRotO = player.getXRot();
        if (activeProxy != null) {
            activeProxy.onPassengerTurned(player);
        }
    }

    public static boolean isEnabledFor(Entity vehicle) {
        return enabled && vehicle != null && activeProxy == vehicle;
    }

    public static boolean isPiloting(Entity vehicle) {
        return activeProxy != null && activeProxy == vehicle;
    }

    public static boolean isEnabled() {
        return enabled && activeProxy != null;
    }

    public static float targetYaw() {
        return targetYaw;
    }

    public static float targetPitch() {
        return targetPitch;
    }

    public static float getCameraPitchOffset(Camera camera, float tickDelta) {
        float fov = ((CameraFovAccess) camera).flyme$getFov(tickDelta);
        return (float) (Math.atan((1.0 - 2.0 * CROSSHAIR_HEIGHT) * Math.tan(fov * Mth.DEG_TO_RAD * 0.5))
                * Mth.RAD_TO_DEG);
    }

    public static float yawInput(Entity vehicle, float manualInput) {
        Minecraft client = Minecraft.getInstance();
        if (!isEnabledFor(vehicle) || manualInput != 0.0f || client.gui.screen() != null || !client.isWindowActive()) {
            return manualInput;
        }
        ClientProxyState state = ClientProxyStateRegistry.get(vehicle);
        ProxyConfigPayload config = state != null ? state.config : null;
        float speed = config != null ? config.yawSpeed() : 3.5f;
        float sensitivity = (config != null ? config.mouseFlightSensitivity() : 1.0f)
                * ClientSettings.get().mouseFlightSensitivity();
        float deadzone = config != null ? config.mouseFlightDeadzone() : 0.0f;
        float vehicleYaw = state != null && state.hasTelemetry ? state.yaw : vehicle.getYRot();
        float pressingX = state != null ? state.pressingInterpolatedX.getSmooth() : 0.0f;
        float error = -Mth.wrapDegrees(targetYaw - vehicleYaw);
        if (Math.abs(error) <= deadzone * 180.0f) {
            return 0.0f;
        }
        return steeringInput(error, speed * sensitivity, pressingX);
    }

    public static float pitchInput(Entity vehicle, float manualInput) {
        Minecraft client = Minecraft.getInstance();
        ClientProxyState state = ClientProxyStateRegistry.get(vehicle);
        boolean airplane = state == null || state.config == null || state.config.airplane();
        boolean onGround = state != null ? state.onGround : vehicle.onGround();
        if (!isEnabledFor(vehicle) || !airplane || onGround || manualInput != 0.0f
                || client.gui.screen() != null || !client.isWindowActive()) {
            return manualInput;
        }
        float speed = state != null && state.config != null ? state.config.pitchSpeed() : 3.5f;
        float sensitivity = (state != null && state.config != null
                ? state.config.mouseFlightSensitivity() : 1.0f)
                * ClientSettings.get().mouseFlightSensitivity();
        float deadzone = state != null && state.config != null
                ? state.config.mouseFlightDeadzone() : 0.0f;
        float vehiclePitch = state != null && state.hasTelemetry ? state.pitch : vehicle.getXRot();
        float pressingZ = state != null ? state.pressingInterpolatedZ.getSmooth() : 0.0f;
        float error = targetPitch - vehiclePitch;
        if (Math.abs(error) <= deadzone * 90.0f) {
            return 0.0f;
        }
        return steeringInput(error, speed * sensitivity, pressingZ);
    }

    private static float steeringInput(float error, float speed, float input) {
        return Mth.clamp((error - input * speed * LOOK_AHEAD_TICKS) / STEERING_ANGLE, -1.0f, 1.0f);
    }

    public static void renderHud(GuiGraphicsExtractor graphics) {
        Minecraft client = Minecraft.getInstance();
        if (!enabled || activeProxy == null || client.gui.screen() != null || client.gui.hud.isHidden()) {
            return;
        }
        Camera camera = client.gameRenderer.mainCamera();
        float tickDelta = camera.getCameraEntityPartialTicks(client.getDeltaTracker());
        double fov = camera.getFov();
        float focalLength = (float) (graphics.guiHeight() / (2.0 * Math.tan(fov * Mth.DEG_TO_RAD * 0.5)));

        // Draw target aim marker when detached (first-person vanilla crosshair is already shifted by HudMixin)
        if (camera.isDetached()) {
            int cx = graphics.guiWidth() / 2;
            int cy = Math.round(graphics.guiHeight() * CROSSHAIR_HEIGHT);
            graphics.fill(cx - 5, cy, cx + 6, cy + 1, 0xCCFFFFFF);
            graphics.fill(cx, cy - 5, cx + 1, cy + 6, 0xCCFFFFFF);
        }

        ClientProxyState state = ClientProxyStateRegistry.get(activeProxy);
        float yaw = state != null ? state.yaw(tickDelta) : activeProxy.getViewYRot(tickDelta);
        float pitch = state != null ? state.pitch(tickDelta) : activeProxy.getViewXRot(tickDelta);
        drawNoseDirection(graphics, camera, Vec3.directionFromRotation(pitch, yaw), focalLength);
    }

    private static void drawNoseDirection(GuiGraphicsExtractor graphics, Camera camera,
                                          Vec3 direction, float focalLength) {
        Vector3f vector = direction.toVector3f();
        float depth = vector.dot(camera.forwardVector());
        if (depth <= 0.0f) {
            return;
        }

        float x = graphics.guiWidth() * 0.5f - vector.dot(camera.leftVector()) * focalLength / depth;
        float y = graphics.guiHeight() * 0.5f - vector.dot(camera.upVector()) * focalLength / depth;
        if (x < 8 || y < 8 || x >= graphics.guiWidth() - 8 || y >= graphics.guiHeight() - 8) {
            return;
        }

        int ix = Math.round(x);
        int iy = Math.round(y);
        int color = 0xFF4ADE80;
        graphics.fill(ix - 4, iy - 4, ix + 5, iy - 3, color);
        graphics.fill(ix - 4, iy + 4, ix + 5, iy + 5, color);
        graphics.fill(ix - 4, iy - 3, ix - 3, iy + 4, color);
        graphics.fill(ix + 4, iy - 3, ix + 5, iy + 4, color);
        graphics.fill(ix, iy, ix + 1, iy + 1, color);
    }

    private static boolean isOwnedOrActiveProxy(Entity entity) {
        if (entity == null) {
            return false;
        }
        if (ClientProxyStateRegistry.isManagedProxy(entity)) {
            return true;
        }
        return entity.getCustomName() != null && ProxyTags.PROXY.equals(entity.getCustomName().getString());
    }
}
