package com.dooji.jrm.client.render.cache;

import com.dooji.jrm.Constants;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.ByteBufferBuilder;
import com.mojang.blaze3d.vertex.MeshData;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexBuffer;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.ShaderInstance;
import org.joml.Matrix4f;
import org.joml.Matrix4fStack;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

public final class RenderCacheBuffers {
    private RenderCacheBuffers() {
    }

    static class CachedDraw {
        private final RenderType renderType;
        private final VertexBuffer vertexBuffer;

        private CachedDraw(RenderType renderType, VertexBuffer vertexBuffer) {
            this.renderType = renderType;
            this.vertexBuffer = vertexBuffer;
        }

        RenderType renderType() {
            return renderType;
        }

        VertexBuffer vertexBuffer() {
            return vertexBuffer;
        }
    }

    private static class CaptureBuilder {
        private final ByteBufferBuilder byteBuffer;
        private final BufferBuilder bufferBuilder;

        private CaptureBuilder(RenderType renderType) {
            this.byteBuffer = new ByteBufferBuilder(renderType.bufferSize());
            this.bufferBuilder = new BufferBuilder(byteBuffer, renderType.mode(), renderType.format());
        }

        private void close() {
            byteBuffer.close();
        }
    }

    static class CaptureBufferSource implements MultiBufferSource, AutoCloseable {
        private final Map<RenderType, CaptureBuilder> builders = new LinkedHashMap<>();

        @Override
        public VertexConsumer getBuffer(RenderType renderType) {
            return builders.computeIfAbsent(renderType, CaptureBuilder::new).bufferBuilder;
        }

        List<CachedDraw> bakeDraws() {
            List<CachedDraw> draws = new ArrayList<>();
            try {
                for (Map.Entry<RenderType, CaptureBuilder> entry : builders.entrySet()) {
                    MeshData meshData = entry.getValue().bufferBuilder.build();
                    if (meshData == null) {
                        continue;
                    }

                    VertexBuffer vertexBuffer = new VertexBuffer(VertexBuffer.Usage.STATIC);
                    vertexBuffer.bind();
                    vertexBuffer.upload(meshData);
                    draws.add(new CachedDraw(entry.getKey(), vertexBuffer));
                }

                VertexBuffer.unbind();
                return draws;
            } catch (RuntimeException exception) {
                Constants.LOGGER.warn("Failed to bake cached render buffer", exception);
                closeDraws(draws);
                VertexBuffer.unbind();
                return List.of();
            } finally {
                close();
            }
        }

        @Override
        public void close() {
            for (CaptureBuilder builder : builders.values()) {
                builder.close();
            }

            builders.clear();
        }
    }

    public static class DrawQueue {
        private final List<QueuedDraw> queuedDraws = new ArrayList<>();

        void add(CachedDraw draw, double x, double y, double z) {
            queuedDraws.add(new QueuedDraw(draw, (float) x, (float) y, (float) z, -1.0f));
        }

        void add(CachedDraw draw, double x, double y, double z, double fogDistance) {
            queuedDraws.add(new QueuedDraw(draw, (float) x, (float) y, (float) z, (float) fogDistance));
        }

        public void draw(PoseStack poseStack) {
            if (queuedDraws.isEmpty()) {
                return;
            }

            Map<RenderType, List<QueuedDraw>> drawsByRenderType = new LinkedHashMap<>();
            for (QueuedDraw queuedDraw : queuedDraws) {
                drawsByRenderType.computeIfAbsent(queuedDraw.draw.renderType(), ignored -> new ArrayList<>()).add(queuedDraw);
            }

            Matrix4f basePose = new Matrix4f(poseStack.last().pose());
            Matrix4f projectionMatrix = RenderSystem.getProjectionMatrix();
            Matrix4fStack modelView = RenderSystem.getModelViewStack();
            for (Map.Entry<RenderType, List<QueuedDraw>> entry : drawsByRenderType.entrySet()) {
                RenderType renderType = entry.getKey();
                renderType.setupRenderState();
                ShaderInstance shader = RenderSystem.getShader();
                for (QueuedDraw queuedDraw : entry.getValue()) {
                    modelView.pushMatrix();
                    modelView.mul(basePose);
                    modelView.translate(queuedDraw.x, queuedDraw.y, queuedDraw.z);
                    RenderSystem.applyModelViewMatrix();
                    VertexBuffer vertexBuffer = queuedDraw.draw.vertexBuffer();
                    vertexBuffer.bind();
                    if (queuedDraw.fogDistance >= 0.0f) {
                        drawWithFog(vertexBuffer, RenderSystem.getModelViewMatrix(), projectionMatrix, shader, queuedDraw.fogDistance);
                    } else {
                        vertexBuffer.drawWithShader(RenderSystem.getModelViewMatrix(), projectionMatrix, shader);
                    }
                    modelView.popMatrix();
                }

                renderType.clearRenderState();
            }

            queuedDraws.clear();
            VertexBuffer.unbind();
            RenderSystem.applyModelViewMatrix();
        }
    }

    static void drawCached(List<CachedDraw> draws, PoseStack poseStack) {
        drawCached(draws, poseStack, -1.0);
    }

    static void drawCached(List<CachedDraw> draws, PoseStack poseStack, double fogDistance) {
        if (draws.isEmpty()) {
            return;
        }

        Matrix4fStack modelView = RenderSystem.getModelViewStack();
        modelView.pushMatrix();
        modelView.mul(poseStack.last().pose());
        RenderSystem.applyModelViewMatrix();
        for (CachedDraw draw : draws) {
            RenderType renderType = draw.renderType();
            VertexBuffer vertexBuffer = draw.vertexBuffer();
            renderType.setupRenderState();
            vertexBuffer.bind();
            if (fogDistance >= 0.0) {
                drawWithFog(vertexBuffer, RenderSystem.getModelViewMatrix(), RenderSystem.getProjectionMatrix(), RenderSystem.getShader(), (float) fogDistance);
            } else {
                vertexBuffer.drawWithShader(RenderSystem.getModelViewMatrix(), RenderSystem.getProjectionMatrix(), RenderSystem.getShader());
            }
            renderType.clearRenderState();
        }

        VertexBuffer.unbind();
        modelView.popMatrix();
        RenderSystem.applyModelViewMatrix();
    }

    private static void drawWithFog(VertexBuffer vertexBuffer, Matrix4f modelViewMatrix, Matrix4f projectionMatrix, ShaderInstance shader, float fogDistance) {
        float fogStart = RenderSystem.getShaderFogStart();
        float fogEnd = RenderSystem.getShaderFogEnd();
        RenderSystem.setShaderFogStart(fogStart - fogDistance);
        RenderSystem.setShaderFogEnd(fogEnd - fogDistance);
        try {
            vertexBuffer.drawWithShader(modelViewMatrix, projectionMatrix, shader);
        } finally {
            RenderSystem.setShaderFogStart(fogStart);
            RenderSystem.setShaderFogEnd(fogEnd);
        }
    }

    static void closeDraws(List<CachedDraw> draws) {
        for (CachedDraw draw : draws) {
            draw.vertexBuffer().close();
        }
    }

    private record QueuedDraw(CachedDraw draw, float x, float y, float z, float fogDistance) {}
}
