package dev.flymetothemcoo.adapter262.client.state;

import dev.flymetothemcoo.core.render.NearGroundHysteresis;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.Entity;

/**
 * Per-vehicle light context. Terrain is probed at 2 Hz (ten-tick cadence) and fed through the
 * shared hysteresis so taxi/landing lights do not flicker while skimming the ground.
 */
public final class ClientLightState {
    private static final int SCAN_INTERVAL_TICKS = 10;
    private static final int MAX_SCAN_DEPTH = 40;
    private static final float NO_TERRAIN_DISTANCE = 64f;

    private final NearGroundHysteresis nearGround = new NearGroundHysteresis();
    private final BlockPos.MutableBlockPos cursor = new BlockPos.MutableBlockPos();
    private int scanCooldown;
    private float terrainDistance = NO_TERRAIN_DISTANCE;

    public void tick(Minecraft client, Entity entity) {
        if (client == null || entity == null) {
            nearGround.reset();
            terrainDistance = NO_TERRAIN_DISTANCE;
            return;
        }
        if (--scanCooldown <= 0) {
            scanCooldown = SCAN_INTERVAL_TICKS;
            terrainDistance = scanTerrainDistance(client, entity);
        }
        nearGround.update(terrainDistance);
    }

    public boolean nearGround() {
        return nearGround.nearGround();
    }

    public float terrainDistance() {
        return terrainDistance;
    }

    public void reset() {
        nearGround.reset();
        terrainDistance = NO_TERRAIN_DISTANCE;
        scanCooldown = 0;
    }

    private float scanTerrainDistance(Minecraft client, Entity entity) {
        if (client.level == null) {
            return NO_TERRAIN_DISTANCE;
        }
        int startY = (int) Math.floor(entity.getY()) - 1;
        int x = (int) Math.floor(entity.getX());
        int z = (int) Math.floor(entity.getZ());
        for (int offset = 0; offset <= MAX_SCAN_DEPTH; offset++) {
            cursor.set(x, startY - offset, z);
            if (!client.level.getBlockState(cursor).isAir()) {
                return Math.max(0f, (float) (entity.getY() - (cursor.getY() + 1)));
            }
            if (startY - offset < client.level.getMinY()) {
                break;
            }
        }
        return NO_TERRAIN_DISTANCE;
    }
}