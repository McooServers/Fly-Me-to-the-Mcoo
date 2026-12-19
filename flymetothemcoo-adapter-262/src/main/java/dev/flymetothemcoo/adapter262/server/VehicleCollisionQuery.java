package dev.flymetothemcoo.adapter262.server;

import dev.flymetothemcoo.core.physics.SweptBlockCollision;
import java.util.Arrays;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * Allocation-free block collision query for one {@link VehicleRuntime}.
 *
 * <p>Extracted verbatim from the former {@code VehicleRuntime.LevelCollisionQuery}: the same flat
 * {@code double[]} box cache, the same Stage-0 heightmap proofs and the same vanilla fallback for
 * unloaded chunks. A single level reference is rebound before each resolution, so no per-tick
 * wrapper object or lambda is created.</p>
 */
final class VehicleCollisionQuery implements SweptBlockCollision.SweepProbe,
        SweptBlockCollision.BlockProbe {
    private static final int BOX_STRIDE = 6;
    private static final int INITIAL_BOX_CAPACITY = 128;

    private final BlockPos.MutableBlockPos surfaceScanPos = new BlockPos.MutableBlockPos();
    private ServerLevel level;
    private double[] collisionBoxes = new double[BOX_STRIDE * INITIAL_BOX_CAPACITY];
    private int collisionBoxCount;
    private int[] localBoxIndices = new int[INITIAL_BOX_CAPACITY];
    private int localBoxCount;
    private boolean localActive;
    private boolean collisionBoxesReady;
    private double boxOriginX;
    private double boxOriginY;
    private double boxOriginZ;
    private double unionMinX;
    private double unionMinY;
    private double unionMinZ;
    private double unionMaxX;
    private double unionMaxY;
    private double unionMaxZ;
    private final Shapes.DoubleLineConsumer boxConsumer = this::appendBox;

    void setLevel(ServerLevel level) {
        this.level = level;
    }

    @Override
    public boolean isSweptClear(double minX, double minY, double minZ,
                                double maxX, double maxY, double maxZ) {
        return sweptBoxIsAir(minX, minY, minZ, maxX, maxY, maxZ);
    }

    /**
     * One chunk/section walk over the swept union, flattened into exact world-space boxes in a
     * flat {@code double[]}. Full cube shapes are written straight from {@link Shapes#block()}
     * coordinates; only non-cube shapes pay for {@link VoxelShape#forAllBoxes}. The previous
     * {@code getBlockCollisions} iterator allocates an accumulator and AABBs per call, and the
     * old list-based cache re-walked the whole grid up to five times per tick.
     */
    @Override
    public void prepare(double minX, double minY, double minZ,
                        double maxX, double maxY, double maxZ) {
        collisionBoxCount = 0;
        localBoxCount = 0;
        localActive = false;
        collisionBoxesReady = collectCollisionBoxes(minX, minY, minZ, maxX, maxY, maxZ);
    }

    /**
     * Allocation-free equivalent of {@code Level#getBlockCollisions(null, union)} for loaded
     * chunks: skip all-air sections, read the section palette directly and flatten each
     * non-empty shape at its world position.
     *
     * @return {@code false} when a covered chunk is not loaded, so {@link #isFree} can fall
     *         back to the vanilla query instead of silently dropping collision shapes
     */
    private boolean collectCollisionBoxes(double minX, double minY, double minZ,
                                          double maxX, double maxY, double maxZ) {
        unionMinX = minX;
        unionMinY = minY;
        unionMinZ = minZ;
        unionMaxX = maxX;
        unionMaxY = maxY;
        unionMaxZ = maxZ;
        int minBlockX = SweptBlockCollision.blockMin(minX);
        int maxBlockX = SweptBlockCollision.blockMax(maxX);
        int minBlockZ = SweptBlockCollision.blockMin(minZ);
        int maxBlockZ = SweptBlockCollision.blockMax(maxZ);
        // Vanilla BlockCollisions starts one block below floor(minY - 1e-7) so shapes that
        // extend past their own block (a 1.5-block fence/wall top) are still collected.
        int minBlockY = Math.max(Mth.floor(minY - SweptBlockCollision.EDGE_EPSILON) - 1,
                level.getMinY());
        int maxBlockY = Math.min(Mth.floor(maxY - SweptBlockCollision.EDGE_EPSILON),
                level.getMaxY() - 1);
        if (maxBlockX < minBlockX || maxBlockZ < minBlockZ || maxBlockY < minBlockY) {
            return true;
        }
        BlockPos.MutableBlockPos pos = surfaceScanPos;
        for (int chunkX = minBlockX >> 4; chunkX <= maxBlockX >> 4; chunkX++) {
            for (int chunkZ = minBlockZ >> 4; chunkZ <= maxBlockZ >> 4; chunkZ++) {
                LevelChunk chunk = level.getChunkSource().getChunkNow(chunkX, chunkZ);
                if (chunk == null) {
                    return false;
                }
                LevelChunkSection[] sections = chunk.getSections();
                int minSectionIndex = Math.max(0, chunk.getSectionIndex(minBlockY));
                int maxSectionIndex = Math.min(sections.length - 1,
                        chunk.getSectionIndex(Mth.floor(
                                maxY - SweptBlockCollision.EDGE_EPSILON)));
                int minXInChunk = Math.max(minBlockX, chunk.getPos().getMinBlockX());
                int maxXInChunk = Math.min(maxBlockX, chunk.getPos().getMaxBlockX());
                int minZInChunk = Math.max(minBlockZ, chunk.getPos().getMinBlockZ());
                int maxZInChunk = Math.min(maxBlockZ, chunk.getPos().getMaxBlockZ());
                for (int sectionIndex = minSectionIndex;
                     sectionIndex <= maxSectionIndex; sectionIndex++) {
                    LevelChunkSection section = sections[sectionIndex];
                    if (section == null || section.hasOnlyAir()) {
                        continue;
                    }
                    int sectionBottomY = chunk.getSectionYFromSectionIndex(sectionIndex) << 4;
                    int localMinY = Math.max(minBlockY, sectionBottomY) - sectionBottomY;
                    int localMaxY = Math.min(maxBlockY, sectionBottomY + 15) - sectionBottomY;
                    for (int blockX = minXInChunk; blockX <= maxXInChunk; blockX++) {
                        int localX = blockX & 15;
                        for (int blockZ = minZInChunk; blockZ <= maxZInChunk; blockZ++) {
                            int localZ = blockZ & 15;
                            for (int localY = localMinY; localY <= localMaxY; localY++) {
                                BlockState state = section.getBlockState(localX, localY, localZ);
                                if (state.isAir()) {
                                    continue;
                                }
                                int blockY = sectionBottomY + localY;
                                pos.set(blockX, blockY, blockZ);
                                VoxelShape shape = state.getCollisionShape(level, pos);
                                if (shape.isEmpty()) {
                                    continue;
                                }
                                boxOriginX = blockX;
                                boxOriginY = blockY;
                                boxOriginZ = blockZ;
                                if (shape == Shapes.block()) {
                                    // The probe starts one row below the union floor so
                                    // overhanging shapes (1.5-block fence/wall tops) are
                                    // still collected. Full cubes in that row (the ground
                                    // under the feet) can never intersect an isFree query;
                                    // skip them before they bloat every later scan.
                                    if (blockY + 1.0 > unionMinY && blockY < unionMaxY
                                            && blockX + 1.0 > unionMinX && blockX < unionMaxX
                                            && blockZ + 1.0 > unionMinZ && blockZ < unionMaxZ) {
                                        writeBox(blockX, blockY, blockZ,
                                                blockX + 1.0, blockY + 1.0, blockZ + 1.0);
                                    }
                                } else {
                                    shape.forAllBoxes(boxConsumer);
                                }
                            }
                        }
                    }
                }
            }
        }
        return true;
    }

    /** Callback for non-cube shapes: stores the local box translated by the block origin. */
    private void appendBox(double minX, double minY, double minZ,
                           double maxX, double maxY, double maxZ) {
        double worldMinX = minX + boxOriginX;
        double worldMinY = minY + boxOriginY;
        double worldMinZ = minZ + boxOriginZ;
        double worldMaxX = maxX + boxOriginX;
        double worldMaxY = maxY + boxOriginY;
        double worldMaxZ = maxZ + boxOriginZ;
        // A shape that only pokes into the extra probe row without reaching the union can
        // never be hit by an isFree query; keep it out of the per-tick box list.
        if (worldMinX < unionMaxX && worldMaxX > unionMinX
                && worldMinY < unionMaxY && worldMaxY > unionMinY
                && worldMinZ < unionMaxZ && worldMaxZ > unionMinZ) {
            writeBox(worldMinX, worldMinY, worldMinZ, worldMaxX, worldMaxY, worldMaxZ);
        }
    }

    private void writeBox(double minX, double minY, double minZ,
                          double maxX, double maxY, double maxZ) {
        ensureBoxCapacity(collisionBoxCount + 1);
        int base = collisionBoxCount * BOX_STRIDE;
        collisionBoxes[base] = minX;
        collisionBoxes[base + 1] = minY;
        collisionBoxes[base + 2] = minZ;
        collisionBoxes[base + 3] = maxX;
        collisionBoxes[base + 4] = maxY;
        collisionBoxes[base + 5] = maxZ;
        collisionBoxCount++;
    }

    private void ensureBoxCapacity(int boxes) {
        int needed = boxes * BOX_STRIDE;
        if (needed <= collisionBoxes.length) {
            return;
        }
        int length = collisionBoxes.length;
        while (length < needed) {
            length <<= 1;
        }
        collisionBoxes = Arrays.copyOf(collisionBoxes, length);
    }

    @Override
    public void prepareLocal(double minX, double minY, double minZ,
                             double maxX, double maxY, double maxZ) {
        localBoxCount = 0;
        for (int index = 0; index < collisionBoxCount; index++) {
            if (intersects(index, minX, minY, minZ, maxX, maxY, maxZ)) {
                ensureLocalCapacity(localBoxCount + 1);
                localBoxIndices[localBoxCount++] = index;
            }
        }
        localActive = true;
    }

    private void ensureLocalCapacity(int boxes) {
        if (boxes <= localBoxIndices.length) {
            return;
        }
        int length = localBoxIndices.length;
        while (length < boxes) {
            length <<= 1;
        }
        localBoxIndices = Arrays.copyOf(localBoxIndices, length);
    }

    @Override
    public void clearLocal() {
        localActive = false;
        localBoxCount = 0;
    }

    @Override
    public boolean isFree(double minX, double minY, double minZ,
                          double maxX, double maxY, double maxZ) {
        if (!collisionBoxesReady) {
            return level.noBlockCollision(null,
                    new AABB(minX, minY, minZ, maxX, maxY, maxZ));
        }
        if (localActive) {
            for (int index = 0; index < localBoxCount; index++) {
                if (intersects(localBoxIndices[index], minX, minY, minZ, maxX, maxY, maxZ)) {
                    return false;
                }
            }
            return true;
        }
        for (int index = 0; index < collisionBoxCount; index++) {
            if (intersects(index, minX, minY, minZ, maxX, maxY, maxZ)) {
                return false;
            }
        }
        return true;
    }

    /** Exact {@code AABB.intersects} semantics against the flat cached box {@code index}. */
    private boolean intersects(int index, double minX, double minY, double minZ,
                               double maxX, double maxY, double maxZ) {
        int base = index * BOX_STRIDE;
        return collisionBoxes[base] < maxX && collisionBoxes[base + 3] > minX
                && collisionBoxes[base + 1] < maxY && collisionBoxes[base + 4] > minY
                && collisionBoxes[base + 2] < maxZ && collisionBoxes[base + 5] > minZ;
    }

    /**
     * Stage 0: conservative proof that the swept box contains no collision blocks. Any missing
     * chunk or non-air section without a safe heightmap column falls back to Stage 1.
     */
    private boolean sweptBoxIsAir(double minX, double minY, double minZ,
                                  double maxX, double maxY, double maxZ) {
        if (!Double.isFinite(minX) || !Double.isFinite(minY) || !Double.isFinite(minZ)
                || !Double.isFinite(maxX) || !Double.isFinite(maxY) || !Double.isFinite(maxZ)) {
            return false;
        }
        if (maxY <= level.getMinY() || minY >= level.getMaxY()) {
            return true;
        }
        int minBlockX = SweptBlockCollision.blockMin(minX);
        int maxBlockX = SweptBlockCollision.blockMax(maxX);
        int minBlockZ = SweptBlockCollision.blockMin(minZ);
        int maxBlockZ = SweptBlockCollision.blockMax(maxZ);
        if (maxBlockX < minBlockX || maxBlockZ < minBlockZ) {
            return true;
        }
        for (int chunkX = minBlockX >> 4; chunkX <= maxBlockX >> 4; chunkX++) {
            for (int chunkZ = minBlockZ >> 4; chunkZ <= maxBlockZ >> 4; chunkZ++) {
                LevelChunk chunk = level.getChunkSource().getChunkNow(chunkX, chunkZ);
                if (chunk == null) {
                    return false;
                }
                if (sectionRangeHasOnlyAir(chunk, minY, maxY)) {
                    continue;
                }
                if (columnsAboveSurface(chunk, minBlockX, maxBlockX, minBlockZ, maxBlockZ, minY)) {
                    continue;
                }
                if (columnsClearOfCollisions(chunk, minBlockX, maxBlockX, minBlockZ,
                        maxBlockZ, minY)) {
                    continue;
                }
                return false;
            }
        }
        return true;
    }

    private static boolean sectionRangeHasOnlyAir(LevelChunk chunk, double minY, double maxY) {
        LevelChunkSection[] sections = chunk.getSections();
        int minIndex = Math.max(0, chunk.getSectionIndex(Mth.floor(minY)));
        int maxIndex = Math.min(sections.length - 1,
                chunk.getSectionIndex(Mth.floor(maxY - SweptBlockCollision.EDGE_EPSILON)));
        for (int index = minIndex; index <= maxIndex; index++) {
            if (!sections[index].hasOnlyAir()) {
                return false;
            }
        }
        return true;
    }

    private static boolean columnsAboveSurface(LevelChunk chunk, int minBlockX, int maxBlockX,
                                               int minBlockZ, int maxBlockZ, double minY) {
        int minX = Math.max(minBlockX, chunk.getPos().getMinBlockX());
        int maxX = Math.min(maxBlockX, chunk.getPos().getMaxBlockX());
        int minZ = Math.max(minBlockZ, chunk.getPos().getMinBlockZ());
        int maxZ = Math.min(maxBlockZ, chunk.getPos().getMaxBlockZ());
        for (int blockX = minX; blockX <= maxX; blockX++) {
            for (int blockZ = minZ; blockZ <= maxZ; blockZ++) {
                int topmostBlockY = chunk.getHeight(Heightmap.Types.WORLD_SURFACE,
                        blockX & 15, blockZ & 15);
                if (!SweptBlockCollision.aboveSurface(minY, topmostBlockY)) {
                    return false;
                }
            }
        }
        return true;
    }

    /**
     * Stage 0 refinement for grounded/low sweeps: the vanilla motion-blocking heightmap reports
     * the highest collision-bearing block per column, so a single precise collision-height check
     * per covered column can prove the whole swept box clear. This avoids the full 3D
     * {@code getBlockCollisions} walk for ordinary flat-ground taxiing. Any column whose highest
     * block reaches into the box (step, wall, fence, snow layer, fluid-covered column) falls back
     * to the exact scan, keeping the fast path strictly conservative.
     */
    private boolean columnsClearOfCollisions(LevelChunk chunk,
                                             int minBlockX, int maxBlockX,
                                             int minBlockZ, int maxBlockZ, double minY) {
        int minX = Math.max(minBlockX, chunk.getPos().getMinBlockX());
        int maxX = Math.min(maxBlockX, chunk.getPos().getMaxBlockX());
        int minZ = Math.max(minBlockZ, chunk.getPos().getMinBlockZ());
        int maxZ = Math.min(maxBlockZ, chunk.getPos().getMaxBlockZ());
        BlockPos.MutableBlockPos pos = surfaceScanPos;
        LevelChunkSection[] sections = chunk.getSections();
        for (int blockX = minX; blockX <= maxX; blockX++) {
            for (int blockZ = minZ; blockZ <= maxZ; blockZ++) {
                int topmostBlockY = chunk.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES,
                        blockX & 15, blockZ & 15);
                // A missing/uninitialised heightmap column must never prove the box clear.
                if (topmostBlockY <= level.getMinY()) {
                    return false;
                }
                // Direct section-palette read: this runs for every covered column on every
                // grounded/low sweep, and a Level#getBlockState call would repeat the chunk-map
                // lookup 40-80 times per vehicle tick.
                int sectionIndex = chunk.getSectionIndex(topmostBlockY);
                BlockState state;
                if (sectionIndex < 0 || sectionIndex >= sections.length
                        || sections[sectionIndex] == null) {
                    return false;
                }
                state = sections[sectionIndex].getBlockState(blockX & 15,
                        topmostBlockY & 15, blockZ & 15);
                if (state.isAir()) {
                    continue;
                }
                // Fluids can hide a solid block below the surface; keep the exact path for them.
                if (!state.getFluidState().isEmpty()) {
                    return false;
                }
                pos.set(blockX, topmostBlockY, blockZ);
                VoxelShape shape = state.getCollisionShape(level, pos);
                if (shape.isEmpty()) {
                    continue;
                }
                if (topmostBlockY + shape.max(Direction.Axis.Y) > minY) {
                    return false;
                }
            }
        }
        return true;
    }
}
