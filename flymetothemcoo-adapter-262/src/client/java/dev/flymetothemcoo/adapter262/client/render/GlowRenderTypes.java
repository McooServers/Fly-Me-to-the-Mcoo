package dev.flymetothemcoo.adapter262.client.render;

import com.mojang.blaze3d.pipeline.BindGroupLayout;
import com.mojang.blaze3d.pipeline.BlendFunction;
import com.mojang.blaze3d.pipeline.ColorTargetState;
import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.PrimitiveTopology;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import dev.flymetothemcoo.core.FlyMeToTheMcoo;
import java.util.HashMap;
import java.util.Map;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.renderer.rendertype.RenderSetup;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.resources.Identifier;

/**
 * Additive, fully emissive render pipeline for vehicle lights.
 *
 * <p>The vanilla {@code entityTranslucentEmissive} type uses source-alpha blending. Drawing a
 * semi-transparent light cone or flare with it darkens everything behind the geometry whenever the
 * author did not bake a perfectly white texture, which is exactly the "grey/black fog" seen in the
 * playtest screenshots. Light must add energy instead. 26.2's {@link BlendFunction#ADDITIVE} is
 * {@code ONE, ONE} and therefore ignores the sampled alpha entirely; with white RGB texels that
 * turns every radial flare into a hard-edged square. {@link BlendFunction#LIGHTNING} is
 * {@code SRC_ALPHA, ONE}, so the pre-multiplied radial/axial RGB falloff in our textures is weighted
 * by alpha and fades cleanly to zero. The implementation is our own GPL-3.0 code built on public
 * 26.2 APIs; it does not copy Civilian Aviation sources.</p>
 */
public final class GlowRenderTypes {
    private static final BindGroupLayout TEXTURE_LAYOUT = BindGroupLayout.builder()
            .withSampler("Sampler0")
            .build();

    /**
     * Position/colour/texture/overlay/light/normal vertex layout shared with entity rendering, so
     * the same vertex writers used for model faces work unchanged.
     */
    public static final RenderPipeline ADDITIVE_GLOW = RenderPipeline
            .builder(RenderPipelines.MATRICES_FOG_SNIPPET)
            .withLocation(Identifier.fromNamespaceAndPath(FlyMeToTheMcoo.MOD_ID,
                    "pipeline/additive_glow"))
            .withVertexShader("core/entity")
            .withFragmentShader("core/entity")
            .withShaderDefine("EMISSIVE")
            .withShaderDefine("NO_OVERLAY")
            .withShaderDefine("NO_CARDINAL_LIGHTING")
            .withBindGroupLayout(TEXTURE_LAYOUT)
            .withColorTargetState(new ColorTargetState(BlendFunction.LIGHTNING))
            .withDepthStencilState(RenderPipelines.ENTITY_TRANSLUCENT_EMISSIVE.getDepthStencilState())
            .withVertexBinding(0, DefaultVertexFormat.ENTITY)
            .withPrimitiveTopology(PrimitiveTopology.QUADS)
            .withCull(false)
            .build();

    private static final Map<Identifier, RenderType> CACHE = new HashMap<>();
    private static boolean registered;

    private GlowRenderTypes() {
    }

    /** Registers the pipeline once per client run; must happen during client initialisation. */
    public static void register() {
        if (registered) {
            return;
        }
        registered = true;
        RenderPipelines.register(ADDITIVE_GLOW);
    }

    public static boolean isRegistered() {
        return registered;
    }

    /**
     * One additive RenderType per texture. Both the solid lamp texture and the radial flare
     * texture are stable identifiers, so the cache never grows during gameplay.
     */
    public static RenderType glow(Identifier texture) {
        return CACHE.computeIfAbsent(texture, id -> RenderType.create("flymetothemcoo_glow",
                RenderSetup.builder(ADDITIVE_GLOW)
                        .withTexture("Sampler0", id)
                        .sortOnUpload()
                        .createRenderSetup()));
    }

    /** Test/diagnostic hook: number of cached texture-bound glow render types. */
    public static int cachedTypeCount() {
        return CACHE.size();
    }
}