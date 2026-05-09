package com.dooji.jrm.client.obj;

import net.minecraft.client.renderer.RenderType;
import net.minecraft.resources.ResourceLocation;

public final class ObjRenderTypes {
    private ObjRenderTypes() {
    }

    public static RenderType entityAdditive(ResourceLocation texture) {
        return RenderType.eyes(texture);
    }

    public static RenderType entityAdditiveNoCull(ResourceLocation texture) {
        return RenderType.entityTranslucentEmissive(texture, false);
    }

    public static RenderType entityFullBright(ResourceLocation texture) {
        return RenderType.eyes(texture);
    }

    public static RenderType entityFullBrightNoCull(ResourceLocation texture) {
        return RenderType.entityTranslucentEmissive(texture, false);
    }
}
