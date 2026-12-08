package com.dooji.jrm.client.render.cache;

import com.dooji.jrm.client.model.RailModelRegistry;
import com.dooji.jrm.client.obj.ObjModel;
import com.dooji.jrm.client.obj.ObjRenderer;
import com.dooji.jrm.client.render.ProceduralJunctionGeometry;
import com.dooji.jrm.client.render.ProceduralJunctionGeometry.Path;
import com.dooji.jrm.rail.RailGeometry;
import com.dooji.jrm.rail.RailSegment;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

public final class RailJunctionRenderCache {
    private static final double railSampleStep = 0.12;
    private static final double railFootClearance = 0.006;
    private static final double crossingNoseScale = 0.08;
    private static final Map<JunctionKey, CachedJunction> junctionCache = new HashMap<>();

    private RailJunctionRenderCache() {
    }

    public static void render(Level level, List<ProceduralJunctionGeometry.Layout> layouts, RenderCacheBuffers.DrawQueue drawCollector, Frustum frustum, Vec3 cameraPosition, double renderDistanceBlocks) {
        double maxDistanceSquared = renderDistanceBlocks * renderDistanceBlocks;
        for (ProceduralJunctionGeometry.Layout layout : layouts) {
            double radius = layout.outgoingRenderLength() + layout.config().gauge() + 0.5;
            AABB bounds = AABB.ofSize(layout.origin(), radius * 2.0, radius * 2.0, radius * 2.0);
            if (!frustum.isVisible(bounds) || bounds.distanceToSqr(cameraPosition) > maxDistanceSquared) {
                continue;
            }

            JunctionKey key = new JunctionKey(level.dimension(), layout.modelId(), layout.stem() == null ? null : layout.stem().segment(), layout.straight().segment(), layout.diverging().segment(), layout.divergingSide(), layout.divergingSelected());
            CachedJunction cachedJunction = junctionCache.get(key);
            int packedLight = LevelRenderer.getLightColor(level, BlockPos.containing(layout.origin()));
            if (cachedJunction != null && cachedJunction.packedLight() != packedLight) {
                cachedJunction.close();
                junctionCache.remove(key);
                cachedJunction = null;
            }

            if (cachedJunction == null) {
                cachedJunction = buildJunction(layout, packedLight);
                if (cachedJunction != null) {
                    junctionCache.put(key, cachedJunction);
                }
            }

            if (cachedJunction == null) {
                continue;
            }

            double fogDistance = bounds.getCenter().distanceTo(cameraPosition);
            for (RenderCacheBuffers.CachedDraw draw : cachedJunction.draws()) {
                drawCollector.add(draw, layout.origin().x - cameraPosition.x, layout.origin().y - cameraPosition.y, layout.origin().z - cameraPosition.z, fogDistance);
            }
        }
    }

    public static void clear() {
        for (CachedJunction cachedJunction : junctionCache.values()) {
            cachedJunction.close();
        }

        junctionCache.clear();
        ProceduralJunctionGeometry.clear();
    }

    public static void renderScene(ProceduralJunctionGeometry.Layout layout, PoseStack poseStack, MultiBufferSource buffers, int packedLight) {
        poseStack.pushPose();
        poseStack.translate(layout.origin().x, layout.origin().y, layout.origin().z);
        renderJunction(layout, poseStack.last(), buffers, packedLight);
        poseStack.popPose();
    }

    private static CachedJunction buildJunction(ProceduralJunctionGeometry.Layout layout, int packedLight) {
        RenderCacheBuffers.CaptureBufferSource capture = new RenderCacheBuffers.CaptureBufferSource();
        renderJunction(layout, new PoseStack().last(), capture, packedLight);
        List<RenderCacheBuffers.CachedDraw> draws = capture.bakeDraws();
        return draws.isEmpty() ? null : new CachedJunction(draws, packedLight);
    }

    private static void renderJunction(ProceduralJunctionGeometry.Layout layout, PoseStack.Pose pose, MultiBufferSource buffers, int packedLight) {
        RailProfile railProfile = findRailProfile(RailModelRegistry.get(layout.modelId()).model(), layout.config());
        if (railProfile == null) {
            return;
        }

        RenderContext context = new RenderContext(layout, railProfile, pose, buffers, packedLight);
        double halfGauge = layout.config().gauge() * 0.5;
        int divergingSide = layout.divergingSide();
        Path straight = layout.straight();
        Path diverging = layout.diverging();
        double bladeHeelDistance = layout.bladeHeelDistance();
        double straightCrossingDistance = layout.crossing().straightDistance();
        double divergingCrossingDistance = layout.crossing().divergingDistance();
        double wingRailLength = layout.config().wingRailLength();
        renderStraightRail(context, -layout.stemRenderLength(), layout.outgoingRenderLength(), -divergingSide * halfGauge);
        renderStraightRail(context, -layout.stemRenderLength(), 0.0, divergingSide * halfGauge);
        renderRail(context, diverging, 0.0, layout.outgoingRenderLength(), divergingSide * halfGauge);
        renderBlade(context, straight, diverging, divergingSide * halfGauge, divergingSide, !layout.divergingSelected(), bladeHeelDistance);
        renderBlade(context, diverging, straight, -divergingSide * halfGauge, -divergingSide, layout.divergingSelected(), bladeHeelDistance);
        renderRail(context, straight, bladeHeelDistance, Math.max(bladeHeelDistance, straightCrossingDistance - wingRailLength), divergingSide * halfGauge);
        renderRail(context, diverging, bladeHeelDistance, Math.max(bladeHeelDistance, divergingCrossingDistance - wingRailLength), -divergingSide * halfGauge);
        renderWingRail(context, straight, straightCrossingDistance, divergingSide * halfGauge, diverging, divergingCrossingDistance, -divergingSide * halfGauge);
        renderWingRail(context, diverging, divergingCrossingDistance, -divergingSide * halfGauge, straight, straightCrossingDistance, divergingSide * halfGauge);
        renderCrossingRail(context, straight, straightCrossingDistance, divergingSide * halfGauge, diverging, divergingCrossingDistance, -divergingSide * halfGauge);
        renderCrossingRail(context, diverging, divergingCrossingDistance, -divergingSide * halfGauge, straight, straightCrossingDistance, divergingSide * halfGauge);
        renderCheckRail(context, straight, straightCrossingDistance, -divergingSide * halfGauge, divergingSide);
        renderCheckRail(context, diverging, divergingCrossingDistance, divergingSide * halfGauge, -divergingSide);
    }

    private static void renderBlade(RenderContext context, Path route, Path stockRoute, double lateralOffset, int stockSide, boolean closed, double endDistance) {
        RailModelRegistry.ProceduralJunction config = context.layout().config();
        List<Section> sections = new ArrayList<>();
        int count = sampleCount(endDistance);
        for (int i = 0; i <= count; i++) {
            double distance = endDistance * i / count;
            double progress = (double) i / count;
            double headScale = Mth.lerp(Mth.smoothstep(Mth.clamp(distance / Math.max(0.1, Math.min(config.bladeTaperLength(), endDistance)), 0.0, 1.0)), 0.025, 1.0);
            RailGeometry.RailSample sample = route.sample(distance);
            Vec3 center = offset(sample, lateralOffset);
            Vec3 tangent = flatten(sample.tangent());
            double separation = stockSide * offset(stockRoute.sample(distance), lateralOffset).subtract(center).dot(rightDirection(tangent));
            double gap = closed ? 0.002 : config.bladeOpenGap() * (1.0 - Mth.smoothstep(progress));
            double requiredSeparation = config.railHeadWidth() * 0.5 * (1.0 + headScale) + gap;
            center = center.add(rightDirection(tangent).scale(-stockSide * Math.max(0.0, requiredSeparation - separation)));
            double footScale = Math.min(headScale * Mth.smoothstep(progress), 2.0 * (Math.max(separation, requiredSeparation) - config.railFootWidth() * 0.5 - railFootClearance) / config.railFootWidth());
            sections.add(new Section(center, headScale, Mth.clamp(footScale, 0.0, 1.0)));
        }

        renderSections(context, sections);
    }

    private static void renderWingRail(RenderContext context, Path route, double crossingDistance, double lateralOffset, Path otherRoute, double otherCrossingDistance, double otherLateralOffset) {
        RailModelRegistry.ProceduralJunction config = context.layout().config();
        double railOffset = config.flangewayWidth() + config.railHeadWidth();
        double entryDistance = Math.max(context.layout().bladeHeelDistance(), crossingDistance - 2.0 * railOffset / Math.tan(context.layout().crossing().angleRadians()));
        double endDistance = Math.min(context.layout().outgoingRenderLength(), otherCrossingDistance + 0.5);
        double flareStart = Math.max(otherCrossingDistance + 0.08, endDistance - 0.22);
        RailGeometry.RailSample otherProbe = otherRoute.sample(otherCrossingDistance - 0.1);
        int outwardSide = offset(route.sample(crossingDistance - 0.1), lateralOffset).subtract(offset(otherProbe, otherLateralOffset)).dot(rightDirection(otherProbe.tangent())) >= 0.0 ? 1 : -1;
        List<Section> sections = sampleSections(route, Math.min(entryDistance, Math.max(context.layout().bladeHeelDistance(), crossingDistance - config.wingRailLength())), entryDistance, lateralOffset);
        Vec3 entryPosition = offset(route.sample(entryDistance), lateralOffset);
        Vec3 wingExitPosition = offset(otherRoute.sample(otherCrossingDistance), otherLateralOffset).add(rightDirection(otherRoute.sample(otherCrossingDistance).tangent()).scale(outwardSide * railOffset));
        Vec3 entryTangent = flatten(route.sample(entryDistance).tangent());
        Vec3 wingExitTangent = flatten(otherRoute.sample(otherCrossingDistance).tangent());
        Vec3 delta = wingExitPosition.subtract(entryPosition);
        double tangentCross = entryTangent.x * wingExitTangent.z - entryTangent.z * wingExitTangent.x;
        double divisor = Math.abs(tangentCross) < 1.0e-6 ? 1.0 : tangentCross;
        double entryTangentDistance = (delta.x * wingExitTangent.z - delta.z * wingExitTangent.x) / divisor;
        double wingExitTangentDistance = (delta.x * entryTangent.z - delta.z * entryTangent.x) / divisor;
        Vec3 controlPoint = Math.abs(tangentCross) < 1.0e-6 || entryTangentDistance < 0.0 || wingExitTangentDistance >= 0.0 ? entryPosition.add(wingExitPosition).scale(0.5) : entryPosition.add(entryTangent.scale(entryTangentDistance));
        double wingFootScale = Mth.clamp(2.0 * (railOffset - railFootClearance) / config.railFootWidth() - 1.0, 0.15, 1.0);
        int curveCount = sampleCount(entryPosition.distanceTo(wingExitPosition));
        for (int i = 1; i <= curveCount; i++) {
            double progress = (double) i / curveCount;
            double reverse = 1.0 - progress;
            Vec3 center = entryPosition.scale(reverse * reverse).add(controlPoint.scale(2.0 * reverse * progress)).add(wingExitPosition.scale(progress * progress));
            sections.add(new Section(center, 1.0, Mth.lerp(progress, 1.0, wingFootScale)));
        }

        int endCount = sampleCount(endDistance - otherCrossingDistance);
        for (int i = 1; i <= endCount; i++) {
            double distance = Mth.lerp((double) i / endCount, otherCrossingDistance, endDistance);
            RailGeometry.RailSample sample = otherRoute.sample(distance);
            double flareProgress = Mth.smoothstep(Mth.clamp((distance - flareStart) / (endDistance - flareStart), 0.0, 1.0));
            Vec3 center = wingExitPosition.add(wingExitTangent.scale(distance - otherCrossingDistance)).add(rightDirection(wingExitTangent).scale(outwardSide * Math.min(0.05, config.flangewayWidth()) * flareProgress));
            sections.add(new Section(new Vec3(center.x, sample.position().y, center.z), 1.0, wingFootScale));
        }

        renderSections(context, sections);
    }

    private static void renderCrossingRail(RenderContext context, Path route, double crossingDistance, double lateralOffset, Path otherRoute, double otherCrossingDistance, double otherLateralOffset) {
        double railHeadWidth = context.layout().config().railHeadWidth();
        double crossingNoseLength = Math.min(crossingNoseScale * railHeadWidth / (2.0 * Math.sin(context.layout().crossing().angleRadians() * 0.5)), context.layout().outgoingRenderLength() - crossingDistance - 0.03);
        List<Section> sections = new ArrayList<>();
        int count = sampleCount(context.layout().outgoingRenderLength() - crossingDistance - crossingNoseLength);
        for (int i = 0; i <= count; i++) {
            double distance = Mth.lerp((double) i / count, crossingDistance + crossingNoseLength, context.layout().outgoingRenderLength());
            Vec3 center = offset(route.sample(distance), lateralOffset);
            Vec3 otherCenter = offset(otherRoute.sample(otherCrossingDistance + distance - crossingDistance), otherLateralOffset);
            double railGap = Math.hypot(center.x - otherCenter.x, center.z - otherCenter.z);
            sections.add(new Section(center, Mth.clamp(railGap / railHeadWidth, 0.08, 1.0), Mth.clamp(railGap / context.layout().config().railFootWidth(), 0.01, 1.0)));
        }

        renderSections(context, sections);
    }

    private static void renderCheckRail(RenderContext context, Path route, double crossingDistance, double lateralOffset, int inwardSide) {
        RailModelRegistry.ProceduralJunction config = context.layout().config();
        double railOffset = config.railHeadWidth() * 0.95 + config.flangewayWidth();
        double endDistance = Math.min(context.layout().outgoingRenderLength(), crossingDistance + 0.5);
        double startDistance = Math.max(0.35, endDistance - config.checkRailLength());
        double footScale = Mth.clamp(2.0 * (railOffset - railFootClearance) / config.railFootWidth() - 1.0, 0.15, 1.0);
        List<Section> sections = new ArrayList<>();
        int count = sampleCount(endDistance - startDistance);
        for (int i = 0; i <= count; i++) {
            double distance = Mth.lerp((double) i / count, startDistance, endDistance);
            double edgeDistance = Math.min(distance - startDistance, endDistance - distance);
            double flareProgress = 1.0 - Mth.smoothstep(Mth.clamp(edgeDistance / 0.22, 0.0, 1.0));
            sections.add(new Section(offset(route.sample(distance), lateralOffset + inwardSide * (railOffset + Math.min(0.05, config.flangewayWidth()) * flareProgress)), 0.9, footScale));
        }

        renderSections(context, sections);
    }

    private static void renderStraightRail(RenderContext context, double startDistance, double endDistance, double lateralOffset) {
        List<Section> sections = new ArrayList<>();
        int count = sampleCount(endDistance - startDistance);
        for (int i = 0; i <= count; i++) {
            double distance = Mth.lerp((double) i / count, startDistance, endDistance);
            RailGeometry.RailSample sample;
            if (distance >= 0.0) {
                sample = context.layout().straight().sample(distance);
            } else if (context.layout().stem() != null) {
                sample = context.layout().stem().sample(-distance);
                sample = new RailGeometry.RailSample(sample.position(), sample.tangent().scale(-1.0));
            } else {
                sample = context.layout().straight().sample(0.0);
                sample = new RailGeometry.RailSample(context.layout().origin().add(sample.tangent().scale(distance)), sample.tangent());
            }

            sections.add(new Section(offset(sample, lateralOffset), 1.0, 1.0));
        }

        renderSections(context, sections);
    }

    private static void renderRail(RenderContext context, Path route, double startDistance, double endDistance, double lateralOffset) {
        if (endDistance - startDistance > 0.03) {
            renderSections(context, sampleSections(route, startDistance, endDistance, lateralOffset));
        }
    }

    private static List<Section> sampleSections(Path route, double startDistance, double endDistance, double lateralOffset) {
        List<Section> sections = new ArrayList<>();
        int count = sampleCount(endDistance - startDistance);
        for (int i = 0; i <= count; i++) {
            double distance = Mth.lerp((double) i / count, startDistance, endDistance);
            sections.add(new Section(offset(route.sample(distance), lateralOffset), 1.0, 1.0));
        }

        return sections;
    }

    private static void renderSections(RenderContext context, List<Section> sections) {
        double textureDistance = 0.0;
        for (int i = 0; i < sections.size() - 1; i++) {
            Section first = sections.get(i);
            Section second = sections.get(i + 1);
            Vec3 firstTangent = flatten(sections.get(Math.min(sections.size() - 1, i + 1)).center().subtract(sections.get(Math.max(0, i - 1)).center()));
            Vec3 secondTangent = flatten(sections.get(Math.min(sections.size() - 1, i + 2)).center().subtract(first.center()));
            double length = first.center().distanceTo(second.center());
            double textureStart = textureDistance;
            ObjRenderer.renderDeformed(context.railProfile().model(), context.railProfile().mesh(), context.railProfile().triangles(),
                    context.pose(), context.buffers(), context.packedLight(), OverlayTexture.NO_OVERLAY, false, vertex -> {
                        double progress = (vertex.z() - context.railProfile().minZ()) / (context.railProfile().maxZ() - context.railProfile().minZ());
                        Vec3 center = first.center().lerp(second.center(), progress);
                        Vec3 tangent = flatten(firstTangent.lerp(secondTangent, progress));
                        double scale = vertex.y() <= context.railProfile().footY() ? Mth.lerp(progress, first.footScale(), second.footScale()) : Mth.lerp(progress, first.headScale(), second.headScale());
                        Vec3 position = center.add(rightDirection(tangent).scale((vertex.x() - context.railProfile().centerX()) * scale)).add(0.0, vertex.y(), 0.0).subtract(context.layout().origin());
                        float v = (float) (-(textureStart + length * progress) / (context.railProfile().maxZ() - context.railProfile().minZ()));
                        return new ObjRenderer.DeformedVertex(position, vertex.u(), v);
                    });
            textureDistance += length;
        }
    }

    private static RailProfile findRailProfile(ObjModel model, RailModelRegistry.ProceduralJunction config) {
        for (ObjModel.Mesh candidate : model.meshes()) {
            if (!candidate.material().equals(config.railMaterial())) {
                continue;
            }

            List<ObjModel.Triangle> triangles = new ArrayList<>();
            ObjModel.Bounds bounds = candidate.bounds();
            double footY = Double.POSITIVE_INFINITY;
            for (ObjModel.Triangle triangle : candidate.triangles()) {
                boolean endCap = Mth.equal(triangle.a().z(), triangle.b().z()) && Mth.equal(triangle.a().z(), triangle.c().z());
                if (triangle.a().x() > config.gauge() * 0.35 && triangle.a().x() < config.gauge() * 0.75
                        && triangle.b().x() > config.gauge() * 0.35 && triangle.b().x() < config.gauge() * 0.75
                        && triangle.c().x() > config.gauge() * 0.35 && triangle.c().x() < config.gauge() * 0.75
                        && !endCap) {
                    triangles.add(triangle);
                    for (ObjModel.Vertex vertex : List.of(triangle.a(), triangle.b(), triangle.c())) {
                        if (vertex.y() > bounds.minY() + 1.0e-5) {
                            footY = Math.min(footY, vertex.y());
                        }
                    }
                }
            }

            if (triangles.isEmpty() || !Double.isFinite(footY)) {
                continue;
            }

            return new RailProfile(model, candidate, List.copyOf(triangles), config.gauge() * 0.5, bounds.minZ(), bounds.maxZ(), footY);
        }

        return null;
    }

    private static Vec3 offset(RailGeometry.RailSample sample, double distance) {
        return sample.position().add(rightDirection(sample.tangent()).scale(distance));
    }

    private static Vec3 flatten(Vec3 vector) {
        return new Vec3(vector.x, 0.0, vector.z).normalize();
    }

    private static Vec3 rightDirection(Vec3 tangent) {
        Vec3 direction = flatten(tangent);
        return new Vec3(direction.z, 0.0, -direction.x);
    }

    private static int sampleCount(double length) {
        return Math.max(1, Mth.ceil(length / railSampleStep));
    }

    private record JunctionKey(ResourceKey<Level> dimension, ResourceLocation modelId, RailSegment stem, RailSegment straight, RailSegment diverging, int side, boolean divergingSelected) {}

    private record RenderContext(ProceduralJunctionGeometry.Layout layout, RailProfile railProfile, PoseStack.Pose pose, MultiBufferSource buffers, int packedLight) {}
    private record RailProfile(ObjModel model, ObjModel.Mesh mesh, List<ObjModel.Triangle> triangles, double centerX, double minZ, double maxZ, double footY) {}
    private record Section(Vec3 center, double headScale, double footScale) {}
    private record CachedJunction(List<RenderCacheBuffers.CachedDraw> draws, int packedLight) {
        private void close() {
            RenderCacheBuffers.closeDraws(draws);
        }
    }
}
