package com.dooji.jrm.client.render.cache;

import com.dooji.jrm.client.obj.ObjModel;
import com.dooji.jrm.client.obj.ObjRenderer;
import com.dooji.jrm.client.obj.ObjTransform;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexSorting;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;

import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Set;

public final class ObjStaticRenderCache {
    private static final long cachePruneIntervalNanos = 5_000_000_000L;
    private static final long cacheTtlNanos = 30_000_000_000L;
    private static final Map<StaticRenderKey, StaticCacheEntry> staticCache = new HashMap<>();
    private static long lastCachePruneNanos = 0L;

    private ObjStaticRenderCache() {
    }

    public static boolean renderStatic(ObjModel model, PoseStack poseStack, int packedLight, int packedOverlay, ObjRenderer.ObjRenderOptions options) {
        if (RenderSystem.getVertexSorting() == VertexSorting.ORTHOGRAPHIC_Z) {
            return false;
        }

        List<RenderCacheBuffers.CachedDraw> draws = getDraws(model, packedLight, packedOverlay, options);
        if (draws.isEmpty()) {
            return false;
        }

        RenderCacheBuffers.drawCached(draws, poseStack, fogDistance(model, poseStack));
        return true;
    }

    private static double fogDistance(ObjModel model, PoseStack poseStack) {
        ObjModel.Bounds bounds = model.bounds();
        Matrix4f pose = poseStack.last().pose();
        float centerX = (float) ((bounds.minX() + bounds.maxX()) * 0.5);
        float centerY = (float) ((bounds.minY() + bounds.maxY()) * 0.5);
        float centerZ = (float) ((bounds.minZ() + bounds.maxZ()) * 0.5);
        float x = pose.m00() * centerX + pose.m10() * centerY + pose.m20() * centerZ + pose.m30();
        float y = pose.m01() * centerX + pose.m11() * centerY + pose.m21() * centerZ + pose.m31();
        float z = pose.m02() * centerX + pose.m12() * centerY + pose.m22() * centerZ + pose.m32();
        return Math.sqrt(x * x + y * y + z * z);
    }

    private static List<RenderCacheBuffers.CachedDraw> getDraws(ObjModel model, int packedLight, int packedOverlay, ObjRenderer.ObjRenderOptions options) {
        long nowNanos = System.nanoTime();
        StaticRenderKey cacheKey = StaticRenderKey.of(model, packedLight, packedOverlay, options);
        StaticCacheEntry cacheEntry = staticCache.get(cacheKey);
        if (cacheEntry == null) {
            List<RenderCacheBuffers.CachedDraw> draws = capture(model, packedLight, packedOverlay, options);
            if (draws.isEmpty()) {
                prune(nowNanos);
                return List.of();
            }

            cacheEntry = new StaticCacheEntry(draws, nowNanos);
            staticCache.put(cacheKey, cacheEntry);
        } else {
            cacheEntry.touch(nowNanos);
        }

        prune(nowNanos);
        return cacheEntry.draws;
    }

    private static List<RenderCacheBuffers.CachedDraw> capture(ObjModel model, int packedLight, int packedOverlay, ObjRenderer.ObjRenderOptions options) {
        RenderCacheBuffers.CaptureBufferSource capture = new RenderCacheBuffers.CaptureBufferSource();
        ObjRenderer.render(model, new PoseStack(), capture, packedLight, packedOverlay, options);
        return capture.bakeDraws();
    }

    public static void clear() {
        for (StaticCacheEntry entry : staticCache.values()) {
            entry.close();
        }

        staticCache.clear();
    }

    private static void prune(long nowNanos) {
        if (nowNanos - lastCachePruneNanos < cachePruneIntervalNanos) {
            return;
        }

        lastCachePruneNanos = nowNanos;
        Iterator<Map.Entry<StaticRenderKey, StaticCacheEntry>> iterator = staticCache.entrySet().iterator();
        while (iterator.hasNext()) {
            Map.Entry<StaticRenderKey, StaticCacheEntry> entry = iterator.next();
            if (nowNanos - entry.getValue().lastUsedNanos > cacheTtlNanos) {
                entry.getValue().close();
                iterator.remove();
            }
        }
    }

    private static Set<String> copySet(Set<String> values) {
        return values == null || values.isEmpty() ? Set.of() : Set.copyOf(values);
    }

    private static <T> Map<String, T> copyMap(Map<String, T> values) {
        return values == null || values.isEmpty() ? Map.of() : Map.copyOf(values);
    }

    private static final class StaticCacheEntry implements AutoCloseable {
        private final List<RenderCacheBuffers.CachedDraw> draws;
        private long lastUsedNanos;

        private StaticCacheEntry(List<RenderCacheBuffers.CachedDraw> draws, long lastUsedNanos) {
            this.draws = draws;
            this.lastUsedNanos = lastUsedNanos;
        }

        private void touch(long nowNanos) {
            lastUsedNanos = nowNanos;
        }

        @Override
        public void close() {
            RenderCacheBuffers.closeDraws(draws);
        }
    }

    private record StaticRenderKey(
            ObjModel model,
            int packedLight,
            int packedOverlay,
            boolean backfaceCulling,
            Set<String> includeParts,
            Set<String> includeMaterials,
            Set<String> additiveMaterials,
            Set<String> translucentMaterials,
            Set<String> hiddenParts,
            Map<String, Vec3> offsets,
            Map<String, Integer> tints,
            Map<String, ObjTransform> transforms,
            Map<String, Float> emissive,
            Map<String, ResourceLocation> materialTextures,
            Map<String, Float> screenBrightness,
            Set<String> screenMaterials,
            Set<String> fullBrightParts,
            Set<String> fullBrightMaterials,
            boolean ambientLighting
    ) {
        private static StaticRenderKey of(ObjModel model, int packedLight, int packedOverlay, ObjRenderer.ObjRenderOptions options) {
            ObjRenderer.ObjRenderOptions resolvedOptions = options != null ? options : ObjRenderer.ObjRenderOptions.DEFAULT;
            return new StaticRenderKey(
                    model,
                    packedLight,
                    packedOverlay,
                    resolvedOptions.backfaceCulling(),
                    copySet(resolvedOptions.includeParts()),
                    copySet(resolvedOptions.includeMaterials()),
                    copySet(resolvedOptions.additiveMaterials()),
                    copySet(resolvedOptions.translucentMaterials()),
                    copySet(resolvedOptions.hiddenParts()),
                    copyMap(resolvedOptions.offsets()),
                    copyMap(resolvedOptions.tints()),
                    copyMap(resolvedOptions.transforms()),
                    copyMap(resolvedOptions.emissive()),
                    copyMap(resolvedOptions.materialTextures()),
                    copyMap(resolvedOptions.screenBrightness()),
                    copySet(resolvedOptions.screenMaterials()),
                    copySet(resolvedOptions.fullBrightParts()),
                    copySet(resolvedOptions.fullBrightMaterials()),
                    resolvedOptions.ambientLighting()
            );
        }
    }
}
