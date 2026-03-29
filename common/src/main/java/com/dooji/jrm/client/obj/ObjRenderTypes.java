package com.dooji.jrm.client.obj;

import com.mojang.blaze3d.vertex.VertexFormat;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.resources.ResourceLocation;

public final class ObjRenderTypes extends RenderType {
    private ObjRenderTypes(String name, VertexFormat format, VertexFormat.Mode mode, int bufferSize, boolean affectsCrumbling, boolean sortOnUpload, Runnable setupState, Runnable clearState) {
        super(name, format, mode, bufferSize, affectsCrumbling, sortOnUpload, setupState, clearState);
    }

    public static RenderType entityAdditive(ResourceLocation texture) {
        return RenderType.eyes(texture);
    }

    public static RenderType entityAdditiveNoCull(ResourceLocation texture) {
        return RenderType.entityTranslucentEmissive(texture, false);
    }
}
