package dev.flymetothemcoo.adapter262.server;

import dev.flymetothemcoo.core.VehicleDefinition;
import dev.flymetothemcoo.core.physics.ProxyDismountLocator;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * Minecraft-facing bridge for {@link ProxyDismountLocator}: turns block queries into the pure
 * locator probes and returns a vanilla {@link Vec3} suitable for the dismount mixin.
 */
public final class ProxyDismountBridge {
    private ProxyDismountBridge() {
    }

    public static Vec3 find(Entity proxy, VehicleDefinition definition) {
        if (proxy == null || definition == null) {
            return null;
        }
        Level level = proxy.level();
        ProxyDismountLocator.Position position = ProxyDismountLocator.find(
                proxy.getX(), proxy.getY(), proxy.getZ(), proxy.getYRot(),
                definition.hitbox().width(),
                (x, feetY, z) -> level.noBlockCollision(null, playerBox(x, feetY, z)),
                (x, z, minY, maxY) -> supportTop(level, x, z, minY, maxY));
        return new Vec3(position.x(), position.y(), position.z());
    }

    private static AABB playerBox(double x, double feetY, double z) {
        double half = ProxyDismountLocator.PLAYER_WIDTH * 0.5;
        return new AABB(x - half, feetY, z - half,
                x + half, feetY + ProxyDismountLocator.PLAYER_HEIGHT, z + half);
    }

    /** Highest collision top inside the narrow vertical window, or NaN when unsupported. */
    private static double supportTop(Level level, double x, double z, double minY, double maxY) {
        int blockX = Mth.floor(x);
        int blockZ = Mth.floor(z);
        int topY = Mth.floor(maxY);
        int bottomY = Mth.floor(minY);
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        for (int y = topY; y >= bottomY; y--) {
            pos.set(blockX, y, blockZ);
            BlockState state = level.getBlockState(pos);
            if (state.isAir()) {
                continue;
            }
            VoxelShape shape = state.getCollisionShape(level, pos);
            if (shape.isEmpty()) {
                continue;
            }
            double shapeTop = y + shape.max(Direction.Axis.Y);
            if (shapeTop <= maxY + 1.0E-9 && shapeTop >= minY - 1.0E-9) {
                return shapeTop;
            }
        }
        return Double.NaN;
    }
}