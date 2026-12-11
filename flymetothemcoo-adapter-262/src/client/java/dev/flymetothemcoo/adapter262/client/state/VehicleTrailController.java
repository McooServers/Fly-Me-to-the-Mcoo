package dev.flymetothemcoo.adapter262.client.state;

import com.mojang.math.Axis;
import dev.flymetothemcoo.adapter262.client.state.ClientProxyStateRegistry.ClientProxyState;
import dev.flymetothemcoo.core.ia.TrailEmitterConfig;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.particle.Particle;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.world.entity.Entity;
import org.joml.Matrix4f;
import org.joml.Vector4f;

/**
 * Spawns pack-configured vanilla {@code ParticleTypes.FIREWORK} trails on modded clients.
 *
 * <p>Uses only vanilla particles (Iron Rule 1 / D14). Emitters are local offsets rotated by the
 * same yaw/pitch/roll convention as the world renderer and the seat transform.</p>
 */
final class VehicleTrailController {
    private static final double MAX_DISTANCE_SQ = 96.0 * 96.0;
    /** Main-thread scratch objects: zero hot-path allocation besides the particles themselves. */
    private static final Matrix4f TRANSFORM = new Matrix4f();
    private static final Vector4f LOCAL = new Vector4f();

    private VehicleTrailController() {
    }

    static void tick(Minecraft client, Map<Integer, ClientProxyState> states) {
        ClientLevel level = client.level;
        if (level == null || states.isEmpty()) {
            return;
        }
        Entity camera = client.player != null ? client.player : client.getCameraEntity();
        if (camera == null) {
            return;
        }
        for (Map.Entry<Integer, ClientProxyState> entry : states.entrySet()) {
            ClientProxyState state = entry.getValue();
            if (!state.hasTelemetry || !state.posInitialized
                    || state.config == null || state.config.trails().isEmpty()) {
                continue;
            }
            Entity entity = level.getEntity(entry.getKey());
            if (entity == null || entity.isRemoved()) {
                continue;
            }
            double dx = state.posX - camera.getX();
            double dy = state.posY - camera.getY();
            double dz = state.posZ - camera.getZ();
            if (dx * dx + dy * dy + dz * dz > MAX_DISTANCE_SQ) {
                continue;
            }
            double speedMps = Math.sqrt(state.vx * state.vx + state.vy * state.vy
                    + state.vz * state.vz) * 20.0;
            for (TrailEmitterConfig emitter : state.config.trails()) {
                if (speedMps < emitter.minSpeed()) {
                    continue;
                }
                // Ground packs are wheel trails: only emit while actually rolling on the ground.
                if (!state.config.airplane() && !state.onGround) {
                    continue;
                }
                if (entity.tickCount % emitter.interval() != 0) {
                    continue;
                }
                spawn(client, level, state, emitter);
            }
        }
    }

    private static void spawn(Minecraft client, ClientLevel level, ClientProxyState state,
                              TrailEmitterConfig emitter) {
        TRANSFORM.identity()
                .translate((float) state.posX, (float) state.posY, (float) state.posZ)
                .rotate(Axis.YP.rotationDegrees(-state.yaw))
                .rotate(Axis.XP.rotationDegrees(state.pitch))
                .rotate(Axis.ZP.rotationDegrees(state.roll));
        LOCAL.set(emitter.x(), emitter.y(), emitter.z(), 1.0f);
        TRANSFORM.transform(LOCAL);
        double jitter = emitter.spread();
        double wx = LOCAL.x + level.getRandom().nextDouble() * jitter * 2.0 - jitter;
        double wy = LOCAL.y + level.getRandom().nextDouble() * jitter * 2.0 - jitter;
        double wz = LOCAL.z + level.getRandom().nextDouble() * jitter * 2.0 - jitter;
        Particle particle = client.particleEngine.createParticle(ParticleTypes.FIREWORK,
                wx, wy, wz, -state.vx * 0.10, -state.vy * 0.10, -state.vz * 0.10);
        if (particle != null) {
            particle.setLifetime(emitter.lifetime());
        }
    }

    static void clear() {
        TRANSFORM.identity();
        LOCAL.set(0f, 0f, 0f, 1f);
    }
}