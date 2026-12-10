package dev.flymetothemcoo.adapter262.client.render.bbmodel;

/**
 * Data-driven {@code lod0}/{@code lod1} selection derived from {@code VEHICLE_PACK_SPEC.md} §4.3
 * and §8.5. The threshold comes from the synced pack's {@code model.lod_distance}; no 48-block
 * constant is involved.
 *
 * <p>Degradation rules:</p>
 * <ul>
 *   <li>{@code lodDistance <= 0} disables LOD: always render {@code lod0}/all bones.</li>
 *   <li>Beyond the threshold, {@code lod1} replaces {@code lod0} only when the model really has a
 *       {@code lod1} bone; otherwise the model gracefully keeps rendering {@code lod0}/all bones.</li>
 * </ul>
 */
public record LodSelection(boolean near, boolean far, boolean lod1Available) {
    /** Always-near selection used when LOD is disabled or no far mesh exists. */
    public static final LodSelection NEAR = new LodSelection(true, false, false);
    /** Far selection with an available {@code lod1} bone. */
    public static final LodSelection FAR = new LodSelection(false, true, true);

    public static LodSelection select(float distanceToCameraSq, float lodDistance, boolean modelHasLod1) {
        float distanceSq = Float.isFinite(distanceToCameraSq) ? Math.max(0f, distanceToCameraSq) : 0f;
        if (!Float.isFinite(lodDistance) || lodDistance <= 0f) {
            return NEAR;
        }
        boolean beyondThreshold = distanceSq >= lodDistance * lodDistance;
        return of(!beyondThreshold, modelHasLod1);
    }

    /** Explicit near/far request with graceful fallback when no {@code lod1} mesh exists. */
    public static LodSelection of(boolean near, boolean modelHasLod1) {
        if (near || !modelHasLod1) {
            return NEAR;
        }
        return FAR;
    }

    public boolean renderLod0() {
        return near;
    }

    public boolean renderLod1() {
        return far;
    }
}