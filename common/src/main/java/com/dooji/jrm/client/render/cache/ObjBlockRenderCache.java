package com.dooji.jrm.client.render.cache;

import com.dooji.jrm.client.obj.ObjModel;
import com.dooji.jrm.client.obj.ObjRenderer;
import com.dooji.jrm.obj.ObjModelBlockEntity;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.Level;

import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Set;

public class ObjBlockRenderCache {
    private static final long cachePruneIntervalNanos = 5_000_000_000L;
    private static final long cacheTtlNanos = 30_000_000_000L;
    private static long lastCachePruneNanos = 0L;
    private static final Map<StaticRenderKey, StaticCacheEntry> staticCache = new HashMap<>();
    private static int reloadVersion = 0;

    private static class StaticCacheEntry implements AutoCloseable {
        private final List<RenderCacheCommon.CachedDraw> draws;
        private long lastUsedNanos;

        private StaticCacheEntry(List<RenderCacheCommon.CachedDraw> draws, long lastUsedNanos) {
            this.draws = draws;
            this.lastUsedNanos = lastUsedNanos;
        }

        private void touch(long nowNanos) {
            this.lastUsedNanos = nowNanos;
        }

        @Override
        public void close() {
            RenderCacheCommon.closeDraws(draws);
        }
    }

    public static boolean renderStatic(
            ObjModel model, ObjModelBlockEntity entity, PoseStack poseStack, int packedLight,
            int packedOverlay, double scale, double offsetX, double offsetY,
            double offsetZ, Map<String, Integer> tints, Map<String, Integer> emissive
    ) {
        if (model == null || entity == null || poseStack == null || entity.getModelId() == null || entity.getLevel() == null) {
            return false;
        }

        Level level = entity.getLevel();
        long nowNanos = System.nanoTime();
        StaticRenderKey cacheKey = new StaticRenderKey(
                level.dimension(),
                entity.getBlockPos().asLong(),
                entity.getModelId(),
                packedLight,
                packedOverlay,
                Double.doubleToLongBits(scale),
                Double.doubleToLongBits(offsetX),
                Double.doubleToLongBits(offsetY),
                Double.doubleToLongBits(offsetZ),
                reloadVersion,
                copyMap(tints),
                copyMap(emissive));
        StaticCacheEntry cacheEntry = staticCache.get(cacheKey);
        if (cacheEntry == null) {
            cacheEntry = buildStaticCache(model, packedLight, packedOverlay, scale, offsetX, offsetY, offsetZ, tints, emissive, nowNanos);
            if (cacheEntry != null) {
                staticCache.put(cacheKey, cacheEntry);
            }
        }

        if (cacheEntry == null) {
            return false;
        }

        cacheEntry.touch(nowNanos);
        drawCached(cacheEntry, poseStack);
        pruneStaticCache(nowNanos);
        return true;
    }

    private static StaticCacheEntry buildStaticCache(
            ObjModel model, int packedLight, int packedOverlay, double scale,
            double offsetX, double offsetY, double offsetZ, Map<String, Integer> tints,
            Map<String, Integer> emissive, long nowNanos
    ) {
        PoseStack capturePose = new PoseStack();
        RenderCacheCommon.CaptureBufferSource capture = new RenderCacheCommon.CaptureBufferSource();

        capturePose.translate(offsetX, offsetY, offsetZ);
        capturePose.scale((float) scale, (float) scale, (float) scale);

        model.render(capturePose, capture, packedLight, packedOverlay, ObjRenderer.ObjRenderOptions.builder()
                .backfaceCulling(true)
                .tints(tints)
                .build());
        if (!emissive.isEmpty()) {
            int fullBright = LightTexture.FULL_BRIGHT;
            Set<String> emissiveParts = emissive.keySet();
            model.render(capturePose, capture, fullBright, packedOverlay, ObjRenderer.ObjRenderOptions.builder()
                    .backfaceCulling(true)
                    .tints(emissive)
                    .includeParts(emissiveParts)
                    .build());
        }

        List<RenderCacheCommon.CachedDraw> draws = capture.bakeDraws();
        if (draws.isEmpty()) {
            return null;
        }

        return new StaticCacheEntry(draws, nowNanos);
    }

    private static void drawCached(StaticCacheEntry entry, PoseStack poseStack) {
        RenderCacheCommon.drawCached(entry.draws, poseStack);
    }

    private static void pruneStaticCache(long nowNanos) {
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

    public static void clear() {
        for (StaticCacheEntry entry : staticCache.values()) {
            entry.close();
        }

        staticCache.clear();
    }

    public static void onModelsReloaded() {
        reloadVersion++;
        clear();
    }

    private static Map<String, Integer> copyMap(Map<String, Integer> values) {
        return values == null || values.isEmpty() ? Map.of() : Map.copyOf(values);
    }

    private record StaticRenderKey(
            ResourceKey<Level> dimension, long blockPos, ResourceLocation modelId, int packedLight,
            int packedOverlay, long scaleBits, long offsetXBits, long offsetYBits,
            long offsetZBits, int reloadVersion, Map<String, Integer> tints, Map<String, Integer> emissive
    ) {}
}
