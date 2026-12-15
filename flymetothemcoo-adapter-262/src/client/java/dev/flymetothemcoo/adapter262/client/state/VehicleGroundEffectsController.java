package dev.flymetothemcoo.adapter262.client.state;

import dev.flymetothemcoo.adapter262.client.state.ClientProxyStateRegistry.ClientProxyState;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.block.state.BlockState;

/**
 * Vanilla-only ground tyre effects (P6-2): drift/brake smoke and rolling dust.
 *
 * <p>Iron Law 1/8: no custom particle type is registered; only {@code CAMPFIRE_COSY_SMOKE},
 * {@code SMOKE} and {@code BLOCK} are emitted. The controller runs from the existing effects tick
 * (20 Hz), so the per-tick cost is bounded and no per-frame allocation happens beyond the particle
 * options themselves. Smoke fires every 2 ticks, dust every 3 ticks, and both are gated by the
 * authoritative ground telemetry flags rather than local guesses.</p>
 */
final class VehicleGroundEffectsController {
    private static final double MAX_DISTANCE_SQ = 64.0 * 64.0;
    private static final int TIRE_SMOKE_INTERVAL = 2;
    private static final int DUST_INTERVAL = 3;
    private static final float BRAKE_SMOKE_SPEED_MPS = 6f;
    private static final float DUST_SPEED_MPS = 5f;
    private static final BlockPos.MutableBlockPos CURSOR = new BlockPos.MutableBlockPos();

    private VehicleGroundEffectsController() {
    }

    static void tick(Minecraft client, Map<Integer, ClientProxyState> states) {
        ClientLevel level = client.level;
        Entity camera = client.getCameraEntity();
        if (level == null || camera == null || states.isEmpty()) {
            return;
        }
        for (Map.Entry<Integer, ClientProxyState> entry : states.entrySet()) {
            ClientProxyState state = entry.getValue();
            if (state.config == null || state.config.airplane() || !state.hasGroundTelemetry
                    || !state.groundTelemetry.isInitialized() || !state.groundOnGround) {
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
            float speed = state.groundTelemetry.speedMps(1f);
            boolean brakeSmoke = state.groundBraking && speed > BRAKE_SMOKE_SPEED_MPS;
            boolean launchSmoke = state.groundTelemetry.launchCharge(1f) > 0.15f;
            if ((launchSmoke || state.groundDrifting || brakeSmoke)
                    && entity.tickCount % TIRE_SMOKE_INTERVAL == 0) {
                emitTireSmoke(level, state);
            }
            if (speed > DUST_SPEED_MPS && entity.tickCount % DUST_INTERVAL == 0) {
                emitRollingDust(level, state);
            }
        }
    }

    private static void emitTireSmoke(ClientLevel level, ClientProxyState state) {
        float[] rear = rearWheelOffsets(state.config.hitboxWidth());
        for (int side = 0; side < 2; side++) {
            double localX = side == 0 ? -rear[0] : rear[0];
            double localZ = rear[1];
            double[] world = toWorld(state, localX, localZ);
            // Alternating cosy smoke and plain smoke keeps the plume dense but not opaque.
            var particle = (level.getRandom().nextInt(3) == 0) ? ParticleTypes.SMOKE
                    : ParticleTypes.CAMPFIRE_COSY_SMOKE;
            level.addParticle(particle,
                    world[0], state.posY + 0.12, world[1],
                    (level.getRandom().nextDouble() - 0.5) * 0.04,
                    0.02 + level.getRandom().nextDouble() * 0.02,
                    (level.getRandom().nextDouble() - 0.5) * 0.04);
        }
    }

    private static void emitRollingDust(ClientLevel level, ClientProxyState state) {
        float[] rear = rearWheelOffsets(state.config.hitboxWidth());
        for (int side = 0; side < 2; side++) {
            double localX = side == 0 ? -rear[0] : rear[0];
            double[] world = toWorld(state, localX, rear[1]);
            int blockX = Mth.floor(world[0]);
            int blockY = Mth.floor(state.posY - 0.2);
            int blockZ = Mth.floor(world[1]);
            CURSOR.set(blockX, blockY, blockZ);
            BlockState below = level.getBlockState(CURSOR);
            if (below.isAir()) {
                continue;
            }
            level.addParticle(new BlockParticleOption(ParticleTypes.BLOCK, below),
                    world[0], state.posY + 0.05, world[1], 0.0, 0.04, 0.0);
        }
    }

    /**
     * Rear wheel local offsets (track half-width, longitudinal position). Vehicles point at +Z,
     * so the rear is negative Z; the hitbox width drives the track so packs stay configuration
     * driven instead of hardcoding a model id.
     */
    static float[] rearWheelOffsets(float hitboxWidth) {
        float width = Float.isFinite(hitboxWidth) && hitboxWidth > 0f ? hitboxWidth : 1.2f;
        return new float[] {Math.max(0.28f, width * 0.32f), -Math.max(0.5f, width * 0.45f)};
    }

    /** Rotates a vehicle-local (x,z) offset by the smoothed yaw and returns world (x,z). */
    private static double[] toWorld(ClientProxyState state, double localX, double localZ) {
        double yaw = Math.toRadians(state.yaw);
        double cos = Math.cos(yaw);
        double sin = Math.sin(yaw);
        return new double[] {
                state.posX + localX * cos - localZ * sin,
                state.posZ + localX * sin + localZ * cos};
    }
}
