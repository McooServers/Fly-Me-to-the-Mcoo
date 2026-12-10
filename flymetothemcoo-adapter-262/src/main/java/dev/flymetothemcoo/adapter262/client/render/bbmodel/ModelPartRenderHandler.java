package dev.flymetothemcoo.adapter262.client.render.bbmodel;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.function.Predicate;

/**
 * Movable-part registry ported from ImmersiveAircraft 26.2 {@code ModelPartRenderHandler}
 * (GPL-3.0) and decoupled from IA {@code VehicleEntity}. It binds bone names to optional
 * animation callbacks and visibility overrides driven by {@link ModelPartContext}; the renderer
 * supplies a {@link PartTransform} adapter for its {@code PoseStack}.
 *
 * <p>IA v1 scope: bones only. Weapon, banner and sail meshes stay disabled/skipped
 * ({@link #isSuppressed(String)}) per {@code VEHICLE_PACK_SPEC.md} §8.5.</p>
 */
public final class ModelPartRenderHandler {
    /** Additional transform applied to a bone before its children render. */
    private final Map<String, Animation> animations = new LinkedHashMap<>();
    /** Visibility override for a bone; receives the model's own default visibility as context. */
    private final Map<String, Visibility> visibilities = new LinkedHashMap<>();

    /** Applies a transform for a named bone. */
    @FunctionalInterface
    public interface Animation {
        void animate(ModelPartContext context, PartTransform transform);
    }

    /** Overrides bone visibility for a named bone. */
    @FunctionalInterface
    public interface Visibility {
        boolean isVisible(ModelPartContext context, boolean modelDefault);
    }

    public ModelPartRenderHandler addAnimation(String part, Animation animation) {
        if (part != null && animation != null) {
            animations.put(part, animation);
        }
        return this;
    }

    public ModelPartRenderHandler addVisibility(String part, Visibility visibility) {
        if (part != null && visibility != null) {
            visibilities.put(part, visibility);
        }
        return this;
    }

    public boolean hasAnimation(String part) {
        return animations.containsKey(part);
    }

    public boolean hasVisibility(String part) {
        return visibilities.containsKey(part);
    }

    /** Applies the registered animation, if any. */
    public void animate(String part, ModelPartContext context, PartTransform transform) {
        Animation animation = animations.get(part);
        if (animation != null) {
            animation.animate(context, transform);
        }
    }

    /** Resolves the bone visibility, falling back to the model's own flag. */
    public boolean isVisible(String part, ModelPartContext context, boolean modelDefault) {
        Visibility visibility = visibilities.get(part);
        return visibility == null ? modelDefault : visibility.isVisible(context, modelDefault);
    }

    /**
     * Parts that must not render in v1: IA banner meshes need the banner-pattern pipeline, and
     * weapon parts are outside the platform scope (§8.5 / §8.7). Kept as a pure predicate so the
     * contract is unit-tested rather than duplicated in the renderer.
     */
    public static boolean isSuppressed(String partName) {
        return partName.startsWith("banner_") || partName.startsWith("weapon_");
    }

    /**
     * Platform default parts shared by every pack (no vehicle IDs involved):
     * <ul>
     *   <li>{@code engine}: IA quadcopter-style vibration scaled by engine power.</li>
     *   <li>{@code engine_0}/{@code engine_1}: alternate while powered, idle shows frame 0.</li>
     *   <li>{@code wings}: gyrodyne-style wind sway while airborne.</li>
     * </ul>
     */
    public static ModelPartRenderHandler platformDefault() {
        return new ModelPartRenderHandler()
                .addAnimation("engine", (context, transform) -> {
                    if (context.enginePower() <= 0f) {
                        return;
                    }
                    // Deterministic replacement for IA's Random: same visual role, reproducible tests.
                    float amplitude = Math.min(0.02f, context.enginePower() * 0.01f);
                    float phase = context.time() * 37.0f;
                    transform.translate(
                            (float) Math.sin(phase) * amplitude,
                            (float) Math.sin(phase * 1.7f + 0.9f) * amplitude,
                            (float) Math.cos(phase * 1.3f) * amplitude);
                })
                .addVisibility("engine_0", (context, fallback) -> true)
                .addVisibility("engine_1", (context, fallback) ->
                        context.enginePower() > 0.01f && context.tickCount() % 2 != 0)
                .addAnimation("wings", (context, transform) -> {
                    if (context.onGround()) {
                        return;
                    }
                    float sway = 2.0f;
                    transform.rotateDegrees(
                            (float) Math.sin(context.time() / 4.0) * sway,
                            0f,
                            (float) Math.cos(context.time() / 3.0) * sway);
                });
    }

    /** Read-only view used by diagnostics/tests. */
    public Map<String, Predicate<ModelPartContext>> visibilitySnapshot() {
        Map<String, Predicate<ModelPartContext>> snapshot = new LinkedHashMap<>();
        visibilities.forEach((part, visibility) ->
                snapshot.put(part, context -> visibility.isVisible(context, true)));
        return snapshot;
    }
}