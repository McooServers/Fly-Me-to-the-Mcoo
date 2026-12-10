package dev.flymetothemcoo.adapter262.client.camera;

import dev.flymetothemcoo.adapter262.DevHooks;
import dev.flymetothemcoo.adapter262.client.render.bbmodel.BBModelLoader;
import dev.flymetothemcoo.adapter262.client.state.ClientProxyStateRegistry;
import dev.flymetothemcoo.adapter262.client.state.ClientProxyStateRegistry.ClientProxyState;
import dev.flymetothemcoo.core.FlyMeToTheMcoo;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Locale;
import net.minecraft.client.Camera;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.client.gui.components.debug.DebugScreenEntries;
import net.minecraft.client.gui.components.debug.DebugScreenEntryStatus;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Opt-in automated probe for T3 headless verification ({@code -Dflymetothemcoo.t3probe=true}).
 * Strictly inert unless the JVM property is enabled.
 */
public final class T3VerificationProbe {
    private static final Logger LOGGER = LoggerFactory.getLogger(FlyMeToTheMcoo.MOD_ID + "/t3probe");
    private static final boolean ENABLED = DevHooks.flag("flymetothemcoo.t3probe");
    private static final String OUT_DIR = System.getProperty("flymetothemcoo.t3probe.out", "");

    private static Entity trackedVehicle;
    private static int ridingTicks;
    private static int stage;
    private static boolean capturedActive;
    private static int dismountCountdown = -1;

    private T3VerificationProbe() {
    }

    public static void tick(Minecraft client) {
        if (!ENABLED || client.player == null || client.level == null) {
            return;
        }
        Entity vehicle = client.player.getVehicle();
        if (vehicle != null && ClientProxyStateRegistry.isManagedProxy(vehicle)) {
            if (vehicle != trackedVehicle) {
                trackedVehicle = vehicle;
                ridingTicks = 0;
                stage = 0;
                capturedActive = false;
                dismountCountdown = -1;
                BBModelLoader.get(Identifier.fromNamespaceAndPath(
                        FlyMeToTheMcoo.MOD_ID, "objects/bamboo_hopper.bbmodel"));
            }
            ridingTicks++;
            ClientProxyState state = ClientProxyStateRegistry.get(vehicle);
            Camera cam = client.gameRenderer.mainCamera();
            if (stage == 0 && ridingTicks == 20) {
                stage = 1;
                client.options.setCameraType(CameraType.FIRST_PERSON);
                client.debugEntries.setStatus(DebugScreenEntries.ENTITY_HITBOXES, DebugScreenEntryStatus.ALWAYS_ON);
            } else if (stage == 1 && ridingTicks == 25) {
                stage = 2;
                logSnapshot("STAGE1_FIRST_PERSON_HITBOX", client, vehicle, state, cam);
                grab(client, "t3-cam-first-person.png");
            } else if (stage == 2 && ridingTicks == 60) {
                stage = 3;
                client.options.setCameraType(CameraType.THIRD_PERSON_BACK);
            } else if (stage == 3 && ridingTicks == 65) {
                stage = 4;
                logSnapshot("STAGE2_THIRD_PERSON", client, vehicle, state, cam);
                grab(client, "t3-cam-third-person.png");
                grab(client, "t3-anim-idle.png");
            } else if (stage == 4 && ridingTicks == 100) {
                stage = 5;
                MouseFlight.forceSetEnabled(client, true);
            } else if (stage == 5 && ridingTicks == 105) {
                stage = 6;
                logSnapshot("STAGE3_MOUSE_FLIGHT", client, vehicle, state, cam);
                grab(client, "t3-mouseflight.png");
            } else if (stage >= 6 && !capturedActive && state != null
                    && state.enginePower > 0.35f
                    && (Math.abs(state.pressingInterpolatedX.getSmooth()) > 0.15f
                    || Math.abs(state.roll) > 2.0f)) {
                capturedActive = true;
                logSnapshot("STAGE4_ACTIVE_ANIMATION", client, vehicle, state, cam);
                grab(client, "t3-anim-active.png");
            } else if (ridingTicks > 120 && ridingTicks % 40 == 0) {
                logSnapshot("STAGE4_TELEMETRY", client, vehicle, state, cam);
            }
        } else if (trackedVehicle != null) {
            trackedVehicle = null;
            ridingTicks = 0;
            stage = 0;
            capturedActive = false;
            client.options.setCameraType(CameraType.FIRST_PERSON);
            client.debugEntries.setStatus(DebugScreenEntries.ENTITY_HITBOXES, DebugScreenEntryStatus.NEVER);
            dismountCountdown = 5;
        } else if (dismountCountdown > 0) {
            dismountCountdown--;
        } else if (dismountCountdown == 0) {
            dismountCountdown = -1;
            Camera cam = client.gameRenderer.mainCamera();
            Vec3 pos = cam.position();
            LOGGER.info("[t3probe] STAGE5_DISMOUNTED cameraType={} camPos=({},{},{}) camRot=({},{}) mouseFlight={}",
                    client.options.getCameraType(),
                    fmt(pos.x), fmt(pos.y), fmt(pos.z),
                    fmt(cam.yRot()), fmt(cam.xRot()),
                    MouseFlight.isEnabled());
            grab(client, "t3-cam-dismounted.png");
        }
    }

    private static void grab(Minecraft client, String filename) {
        if (OUT_DIR == null || OUT_DIR.isBlank()) {
            return;
        }
        Screenshot.takeScreenshot(client.gameRenderer.mainRenderTarget(), image -> {
            try (image) {
                Path out = Path.of(OUT_DIR, filename);
                Files.createDirectories(out.getParent());
                image.writeToFile(out);
                LOGGER.info("[t3probe] saved screenshot {}", out);
            } catch (Exception exception) {
                LOGGER.warn("[t3probe] screenshot failed {}", filename, exception);
            }
        });
    }

    private static void logSnapshot(String tag, Minecraft client, Entity vehicle,
                                    ClientProxyState state, Camera cam) {
        AABB aabb = vehicle.getBoundingBox();
        Vec3 pos = cam.position();
        double camDist = pos.distanceTo(vehicle.position());
        LOGGER.info(
                "[t3probe] {} cameraType={} camDist={} camPos=({},{},{}) camRot=({},{}) bb=({}x{}x{}) "
                        + "att=(yaw={},pitch={},roll={}) engRot={} press=({},{},{}) mouseFlight={}",
                tag,
                client.options.getCameraType(),
                fmt(camDist),
                fmt(pos.x), fmt(pos.y), fmt(pos.z),
                fmt(cam.yRot()), fmt(cam.xRot()),
                fmt(aabb.getXsize()), fmt(aabb.getYsize()), fmt(aabb.getZsize()),
                state != null ? fmt(state.yaw) : "?",
                state != null ? fmt(state.pitch) : "?",
                state != null ? fmt(state.roll) : "?",
                state != null ? fmt(state.engineRotation.getValue()) : "?",
                state != null ? fmt(state.pressingInterpolatedX.getSmooth()) : "?",
                state != null ? fmt(state.pressingInterpolatedY.getSmooth()) : "?",
                state != null ? fmt(state.pressingInterpolatedZ.getSmooth()) : "?",
                MouseFlight.isEnabled());
    }

    private static String fmt(double v) {
        return String.format(Locale.ROOT, "%.2f", v);
    }
}
