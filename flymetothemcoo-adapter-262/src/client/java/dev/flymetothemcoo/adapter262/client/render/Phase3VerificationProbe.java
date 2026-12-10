package dev.flymetothemcoo.adapter262.client.render;

import dev.flymetothemcoo.adapter262.DevHooks;
import dev.flymetothemcoo.adapter262.client.camera.MouseFlight;
import dev.flymetothemcoo.adapter262.client.render.bbmodel.BBModel;
import dev.flymetothemcoo.adapter262.client.render.bbmodel.BBModelLoader;
import dev.flymetothemcoo.adapter262.client.render.bbmodel.LodSelection;
import dev.flymetothemcoo.adapter262.client.state.ClientProxyStateRegistry;
import dev.flymetothemcoo.adapter262.client.state.ClientProxyStateRegistry.ClientProxyState;
import dev.flymetothemcoo.core.FlyMeToTheMcoo;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Locale;
import java.util.Map;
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
 * Opt-in Phase 3B live verification probe
 * ({@code -Dflymetothemcoo.p3probe=true -Dflymetothemcoo.p3probe.out=<dir>}).
 *
 * <p>Strictly inert unless {@code flymetothemcoo.devHooks=true}. Commands are read from
 * {@code <out>/p3.req} (one per line): {@code shot <name>}, {@code camera first|third|front},
 * {@code mouseflight on|off|toggle}, {@code hitboxes on|off}, {@code look <yaw> <pitch>} and
 * {@code state}.</p>
 */
public final class Phase3VerificationProbe {
    private static final Logger LOGGER = LoggerFactory.getLogger(FlyMeToTheMcoo.MOD_ID + "/p3probe");
    private static final boolean ENABLED = DevHooks.flag("flymetothemcoo.p3probe");
    private static final String OUT_DIR = System.getProperty("flymetothemcoo.p3probe.out", "");

    private static Entity trackedVehicle;
    private static int ridingTicks;

    private Phase3VerificationProbe() {
    }

    public static void tick(Minecraft client) {
        if (!ENABLED || client.player == null || client.level == null || OUT_DIR.isBlank()) {
            return;
        }
        processRequests(client);

        Entity vehicle = client.player.getVehicle();
        if (vehicle != null && ClientProxyStateRegistry.isManagedProxy(vehicle)) {
            if (vehicle != trackedVehicle) {
                trackedVehicle = vehicle;
                ridingTicks = 0;
                LOGGER.info("[p3probe] RIDING entityId={} def={}",
                        vehicle.getId(),
                        ClientProxyStateRegistry.definitionOf(vehicle).orElse("?"));
            }
            ridingTicks++;
            if (ridingTicks % 40 == 0) {
                logSnapshot("PERIODIC", client, vehicle);
            }
        } else if (trackedVehicle != null) {
            trackedVehicle = null;
            ridingTicks = 0;
            LOGGER.info("[p3probe] DISMOUNTED cameraType={} mouseFlight={}",
                    client.options.getCameraType(), MouseFlight.isEnabled());
        }
    }

    private static void processRequests(Minecraft client) {
        Path request = Path.of(OUT_DIR, "p3.req");
        if (!Files.isRegularFile(request)) {
            return;
        }
        try {
            List<String> lines = Files.readAllLines(request);
            Files.deleteIfExists(request);
            for (String raw : lines) {
                String line = raw.trim();
                if (line.isEmpty() || line.startsWith("#")) {
                    continue;
                }
                String[] parts = line.split("\\s+");
                switch (parts[0].toLowerCase(Locale.ROOT)) {
                    case "shot" -> {
                        if (parts.length > 1) {
                            grab(client, parts[1]);
                        }
                    }
                    case "camera" -> {
                        if (parts.length > 1) {
                            CameraType type = switch (parts[1].toLowerCase(Locale.ROOT)) {
                                case "first" -> CameraType.FIRST_PERSON;
                                case "third" -> CameraType.THIRD_PERSON_BACK;
                                case "front" -> CameraType.THIRD_PERSON_FRONT;
                                default -> null;
                            };
                            if (type != null) {
                                client.options.setCameraType(type);
                            }
                        }
                    }
                    case "mouseflight" -> {
                        boolean value = parts.length < 2
                                ? !MouseFlight.isEnabled()
                                : switch (parts[1].toLowerCase(Locale.ROOT)) {
                                    case "on" -> true;
                                    case "off" -> false;
                                    default -> !MouseFlight.isEnabled();
                                };
                        MouseFlight.forceSetEnabled(client, value);
                    }
                    case "hitboxes" -> {
                        boolean on = parts.length > 1
                                && "on".equalsIgnoreCase(parts[1]);
                        client.debugEntries.setStatus(DebugScreenEntries.ENTITY_HITBOXES,
                                on ? DebugScreenEntryStatus.ALWAYS_ON : DebugScreenEntryStatus.NEVER);
                    }
                    case "look" -> {
                        if (parts.length > 2 && client.player != null) {
                            try {
                                float yaw = Float.parseFloat(parts[1]);
                                float pitch = Float.parseFloat(parts[2]);
                                client.player.setYRot(yaw);
                                client.player.yRotO = yaw;
                                client.player.setXRot(pitch);
                                client.player.xRotO = pitch;
                            } catch (NumberFormatException ignored) {
                                LOGGER.warn("[p3probe] invalid look {}", line);
                            }
                        }
                    }
                    case "state" -> logAll(client);
                    default -> LOGGER.warn("[p3probe] unknown request {}", line);
                }
            }
        } catch (Exception exception) {
            LOGGER.warn("[p3probe] request processing failed", exception);
        }
    }

    private static void logAll(Minecraft client) {
        Camera camera = client.gameRenderer.mainCamera();
        Vec3 camPos = camera.position();
        LOGGER.info("[p3probe] STATE cameraType={} mouseFlight={} player={} vehicle={} cam=({},{},{}) rot=({},{})",
                client.options.getCameraType(), MouseFlight.isEnabled(),
                client.player == null ? "?" : client.player.getGameProfile().name(),
                client.player == null || client.player.getVehicle() == null
                        ? "?" : client.player.getVehicle().getId(),
                fmt(camPos.x), fmt(camPos.y), fmt(camPos.z), fmt(camera.yRot()), fmt(camera.xRot()));

        Map<Integer, ClientProxyStateRegistry.ClientProxyState> states =
                stateSnapshot();
        Map<Integer, dev.flymetothemcoo.core.ProxyModelRegistry.Binding> bindings =
                ClientProxyStateRegistry.modelBindingsSnapshot();
        for (Map.Entry<Integer, dev.flymetothemcoo.core.ProxyModelRegistry.Binding> entry
                : bindings.entrySet()) {
            Entity entity = client.level == null ? null : client.level.getEntity(entry.getKey());
            if (entity == null) {
                continue;
            }
            Identifier modelId = ClientProxyStateRegistry.resolveModelId(entity).orElse(null);
            BBModel model = modelId == null ? null : BBModelLoader.get(modelId);
            ClientProxyState state = states.get(entity.getId());
            float lodDistance = state != null && state.config != null
                    ? state.config.lodDistance() : 0f;
            float scale = state != null && state.config != null
                    ? state.config.modelScale() : 1f;
            double distanceSq = camPos.distanceToSqr(entity.getX(), entity.getY(), entity.getZ());
            LodSelection lod = LodSelection.select((float) distanceSq, lodDistance,
                    model != null && model.hasLod1Bone);
            AABB box = entity.getBoundingBox();
            LOGGER.info("[p3probe] ENTITY id={} def={} model={} objects={} hasLod1={} lodDist={} "
                            + "scale={} distance={} lod0={} lod1={} bb=({}x{}x{})",
                    entity.getId(), entry.getValue().definitionId(), modelId,
                    model == null ? -1 : model.objects.size(),
                    model != null && model.hasLod1Bone, fmt(lodDistance), fmt(scale),
                    fmt(Math.sqrt(distanceSq)), lod.renderLod0(), lod.renderLod1(),
                    fmt(box.getXsize()), fmt(box.getYsize()), fmt(box.getZsize()));
            if (state != null && state.config != null) {
                LOGGER.info("[p3probe] CAMERA id={} first=({},{},{}) eye={} third=({},{},{}) "
                                + "mouse=({},{},{})",
                        entity.getId(),
                        fmt(state.config.camOffsetX()), fmt(state.config.camOffsetY()),
                        fmt(state.config.camOffsetZ()), fmt(state.config.eyeHeight()),
                        fmt(state.config.thirdPersonDistance()),
                        fmt(state.config.thirdPersonYOffset()),
                        fmt(state.config.thirdPersonPitchOffset()),
                        state.config.mouseFlightEnabled(),
                        fmt(state.config.mouseFlightSensitivity()),
                        fmt(state.config.mouseFlightDeadzone()));
            }
        }
        if (client.player != null && client.player.getVehicle() != null
                && ClientProxyStateRegistry.isManagedProxy(client.player.getVehicle())) {
            logSnapshot("RIDING", client, client.player.getVehicle());
        }
    }

    private static Map<Integer, ClientProxyState> stateSnapshot() {
        return ClientProxyStateRegistry.stateSnapshot();
    }

    private static void logSnapshot(String tag, Minecraft client, Entity vehicle) {
        ClientProxyState state = ClientProxyStateRegistry.get(vehicle);
        Camera cam = client.gameRenderer.mainCamera();
        Vec3 pos = cam.position();
        AABB box = vehicle.getBoundingBox();
        LOGGER.info("[p3probe] {} t={} camDist={} camPos=({},{},{}) bb=({}x{}x{}) "
                        + "att=(yaw={},pitch={},roll={}) engPow={} engRot={} press=({},{},{}) "
                        + "vel=({},{},{}) onGround={} afterburner={} mouseFlight={}",
                tag, vehicle.tickCount, fmt(pos.distanceTo(vehicle.position())),
                fmt(pos.x), fmt(pos.y), fmt(pos.z),
                fmt(box.getXsize()), fmt(box.getYsize()), fmt(box.getZsize()),
                state == null ? "?" : fmt(state.yaw),
                state == null ? "?" : fmt(state.pitch),
                state == null ? "?" : fmt(state.roll),
                state == null ? "?" : fmt(state.enginePower),
                state == null ? "?" : fmt(state.engineRotation.getValue()),
                state == null ? "?" : fmt(state.pressingInterpolatedX.getSmooth()),
                state == null ? "?" : fmt(state.pressingInterpolatedY.getSmooth()),
                state == null ? "?" : fmt(state.pressingInterpolatedZ.getSmooth()),
                state == null ? "?" : fmt(state.vx),
                state == null ? "?" : fmt(state.vy),
                state == null ? "?" : fmt(state.vz),
                state == null || state.onGround,
                state != null && state.afterburner,
                MouseFlight.isEnabled());
    }

    private static void grab(Minecraft client, String filename) {
        if (filename.isBlank() || filename.contains("..")
                || filename.contains("/") || filename.contains("\\")) {
            return;
        }
        Screenshot.takeScreenshot(client.gameRenderer.mainRenderTarget(), image -> {
            try (image) {
                Path out = Path.of(OUT_DIR, filename);
                Files.createDirectories(out.getParent());
                image.writeToFile(out);
                LOGGER.info("[p3probe] saved screenshot {}", out);
            } catch (Exception exception) {
                LOGGER.warn("[p3probe] screenshot failed {}", filename, exception);
            }
        });
    }

    private static String fmt(double value) {
        return String.format(Locale.ROOT, "%.2f", value);
    }

    private static String fmt(boolean value) {
        return Boolean.toString(value);
    }
}