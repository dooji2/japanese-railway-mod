package com.dooji.jrm.client.obj;

import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.VertexFormat;
import net.minecraft.Util;
import net.minecraft.client.renderer.RenderStateShard;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.resources.ResourceLocation;

import java.util.function.BiFunction;

public final class ObjRenderTypes extends RenderStateShard {
    private static final BiFunction<ResourceLocation, Boolean, RenderType> FULL_BRIGHT = Util.memoize((texture, cull) -> {
        RenderType.CompositeState state = RenderType.CompositeState.builder()
                .setShaderState(RENDERTYPE_ENTITY_TRANSLUCENT_EMISSIVE_SHADER)
                .setTextureState(new TextureStateShard(texture, false, false))
                .setTransparencyState(TRANSLUCENT_TRANSPARENCY)
                .setCullState(cull ? CULL : NO_CULL)
                .setLightmapState(LIGHTMAP)
                .setOverlayState(OVERLAY)
                .setDepthTestState(LEQUAL_DEPTH_TEST)
                .setWriteMaskState(COLOR_DEPTH_WRITE)
                .createCompositeState(false);
        return RenderType.create("jrm_fullbright", DefaultVertexFormat.NEW_ENTITY, VertexFormat.Mode.QUADS, 1536, true, true, state);
    });

    private ObjRenderTypes() {
        super("jrm_obj_render_types", () -> {
        }, () -> {
        });
    }

    public static RenderType entityAdditive(ResourceLocation texture) {
        return RenderType.eyes(texture);
    }

    public static RenderType entityAdditiveNoCull(ResourceLocation texture) {
        return RenderType.entityTranslucentEmissive(texture, false);
    }

    public static RenderType fullBright(ResourceLocation texture, boolean cull) {
        return FULL_BRIGHT.apply(texture, cull);
    }
}
