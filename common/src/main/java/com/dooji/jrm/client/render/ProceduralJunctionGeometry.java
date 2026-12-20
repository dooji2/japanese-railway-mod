package com.dooji.jrm.client.render;

import com.dooji.jrm.client.model.RailModelRegistry;
import com.dooji.jrm.rail.RailClientSegmentCache;
import com.dooji.jrm.rail.RailGeometry;
import com.dooji.jrm.rail.RailNetworkRegistry;
import com.dooji.jrm.rail.RailSegment;
import com.dooji.jrm.rail.RailSegmentIndex;
import com.dooji.jrm.rail.RailTrace;
import com.google.common.collect.Lists;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

public final class ProceduralJunctionGeometry {
    private static final double railSampleStep = 0.12;
    private static final Map<LayoutKey, Optional<Layout>> layoutCache = new HashMap<>();

    private ProceduralJunctionGeometry() {
    }

    public static Frame collect(Level level, List<RailClientSegmentCache.CachedRailSegment> visibleSegments) {
        if (visibleSegments.isEmpty()) {
            return Frame.EMPTY;
        }

        return buildFrame(level, RailNetworkRegistry.get(level), Lists.transform(visibleSegments, RailClientSegmentCache.CachedRailSegment::railSegment), true);
    }

    public static Frame collect(Level level, RailNetworkRegistry railNetwork, List<RailSegment> railSegments) {
        if (railSegments.isEmpty()) {
            return Frame.EMPTY;
        }

        return buildFrame(level, railNetwork, railSegments, false);
    }

    private static Frame buildFrame(Level level, RailNetworkRegistry railNetwork, List<RailSegment> railSegments, boolean cacheLayouts) {
        Set<BlockPos> endpoints = new HashSet<>();
        for (RailSegment segment : railSegments) {
            endpoints.add(segment.startPos());
            endpoints.add(segment.endPos());
        }

        List<Layout> layouts = new ArrayList<>();
        Map<Long, SegmentTrim> trims = new HashMap<>();
        for (BlockPos anchor : endpoints) {
            RailNetworkRegistry.JunctionState state = railNetwork.junctionState(level, anchor);
            if (state == null) {
                continue;
            }

            List<RailSegment> connections = new ArrayList<>();
            for (RailSegment segment : railSegments) {
                if (segment.startPos().distManhattan(anchor) <= 1 || segment.endPos().distManhattan(anchor) <= 1) {
                    connections.add(segment);
                }
            }

            if (connections.size() < 2 || connections.size() > 3) {
                continue;
            }

            ResourceLocation modelId = modelId(level, railNetwork, connections.get(0));
            RailModelRegistry.RailModel railModel = connections.stream().skip(1).allMatch(connection -> modelId.equals(modelId(level, railNetwork, connection))) ? RailModelRegistry.get(modelId) : null;
            if (railModel == null || railModel.proceduralJunction() == null) {
                continue;
            }

            Layout layout;
            if (cacheLayouts) {
                LayoutKey layoutKey = new LayoutKey(anchor, state.facing(), modelId, connections.stream().sorted(Comparator.comparingLong(segment -> RailSegmentIndex.pairKey(segment.startPos(), segment.endPos()))).toList());
                layout = layoutCache.computeIfAbsent(layoutKey, ignored -> Optional.ofNullable(buildLayout(level, railNetwork, anchor, state.facing(), modelId, railModel, connections))).orElse(null);
            } else {
                layout = buildLayout(level, railNetwork, anchor, state.facing(), modelId, railModel, connections);
            }

            if (layout == null) {
                continue;
            }

            if ((layout.stem() != null && layout.stem().hasCant(layout.stemRenderLength()))
                    || layout.straight().hasCant(layout.outgoingRenderLength())
                    || layout.diverging().hasCant(layout.outgoingRenderLength())) {
                continue;
            }

            layouts.add(layout.selected(state.divergingSelected()));
            if (layout.stem() != null) {
                trim(trims, layout.stem(), layout.stemRenderLength());
            }

            trim(trims, layout.straight(), layout.outgoingRenderLength());
            trim(trims, layout.diverging(), layout.outgoingRenderLength());
        }

        return layouts.isEmpty() ? Frame.EMPTY : new Frame(List.copyOf(layouts), Map.copyOf(trims));
    }

    public static void clear() {
        layoutCache.clear();
    }

    private static ResourceLocation modelId(Level level, RailNetworkRegistry railNetwork, RailSegment segment) {
        return level instanceof ClientLevel ? RailClientSegmentCache.getModelId(level, segment) : railNetwork.getModelId(segment);
    }

    private static Layout buildLayout(Level level, RailNetworkRegistry railNetwork, BlockPos anchor, Direction facing, ResourceLocation modelId, RailModelRegistry.RailModel railModel, List<RailSegment> connections) {
        RailModelRegistry.ProceduralJunction config = railModel.proceduralJunction();
        List<Path> paths = new ArrayList<>();
        Vec3 originSum = Vec3.ZERO;
        for (RailSegment segment : connections) {
            RailGeometry.RailCant cant = level instanceof ClientLevel ? RailClientSegmentCache.getCant(level, segment) : railNetwork.getCant(segment);
            Path path = new Path(segment, RailTrace.cached(segment), cant, segment.startPos().distManhattan(anchor) <= segment.endPos().distManhattan(anchor));
            paths.add(path);
            originSum = originSum.add(path.sample(0.0).position());
        }

        Vec3 origin = originSum.scale(1.0 / paths.size());
        for (Path path : paths) {
            if (path.sample(0.0).position().distanceToSqr(origin) > 0.04) {
                return null;
            }
        }

        Vec3 axis = new Vec3(facing.getStepX(), 0.0, facing.getStepZ());
        paths.sort(Comparator.comparingDouble(path -> alignment(path, origin, axis)));
        Path stem = paths.size() == 3 ? paths.remove(0) : null;
        paths.sort(Comparator.comparingDouble(path -> -Math.abs(alignment(path, origin, axis))));
        Path straight = paths.get(0);
        Path diverging = paths.get(paths.size() - 1);
        double maxLength = Math.min(straight.length(), diverging.length()) - 0.35;
        if (maxLength < 2.0) {
            return null;
        }

        int divergingSide = diverging.sample(2.0).position().subtract(straight.sample(2.0).position()).dot(rightDirection(straight.sample(0.0).tangent())) >= 0.0 ? 1 : -1;
        Crossing crossing = findCrossing(straight, diverging, config.gauge(), divergingSide, maxLength);
        if (crossing == null) {
            return null;
        }

        double crossingDistance = Math.max(crossing.straightDistance(), crossing.divergingDistance());
        double outgoingRenderLength = Math.min(maxLength, Math.max(config.bladeLength() + 0.5, crossingDistance + Math.max(config.wingRailLength(), config.checkRailLength()) + 0.75));
        double bladeHeelDistance = findBladeHeel(straight, diverging, config, divergingSide, crossing, outgoingRenderLength);
        if (!Double.isFinite(bladeHeelDistance)) {
            return null;
        }

        double maxStemLength = stem == null ? 0.0 : stem.length() - 0.35;
        if ((stem != null && maxStemLength < 0.5) || outgoingRenderLength <= crossingDistance + 0.25) {
            return null;
        }

        double pieceLength = railModel.pieceLength();
        double stemRenderLength = stem == null ? pieceLength * 0.5 : Math.min(maxStemLength, Math.max(pieceLength * 1.5, 0.75));
        return new Layout(modelId, config, origin, stem, straight, diverging, divergingSide, crossing, stemRenderLength, outgoingRenderLength, bladeHeelDistance, false);
    }

    private static Crossing findCrossing(Path straight, Path diverging, double gauge, int divergingSide, double maxLength) {
        double intersectionStep = 0.05;
        List<Vec3> divergingPoints = new ArrayList<>();
        divergingPoints.add(offset(diverging.sample(0.5 - intersectionStep), -divergingSide * gauge * 0.5));
        for (double distance = 0.5; distance < maxLength; distance += intersectionStep) {
            divergingPoints.add(offset(diverging.sample(distance), -divergingSide * gauge * 0.5));
        }

        Vec3 a0 = offset(straight.sample(0.5 - intersectionStep), divergingSide * gauge * 0.5);
        for (double straightDistance = 0.5; straightDistance < maxLength; straightDistance += intersectionStep) {
            Vec3 a1 = offset(straight.sample(straightDistance), divergingSide * gauge * 0.5);
            double divergingDistance = 0.5;
            for (int divergingIndex = 1; divergingIndex < divergingPoints.size(); divergingIndex++, divergingDistance += intersectionStep) {
                Vec3 b0 = divergingPoints.get(divergingIndex - 1);
                Vec3 b1 = divergingPoints.get(divergingIndex);
                Hit hit = intersect(a0, a1, b0, b1);
                if (hit == null) {
                    continue;
                }

                double straightHit = straightDistance - intersectionStep + hit.a() * intersectionStep;
                double divergingHit = divergingDistance - intersectionStep + hit.b() * intersectionStep;
                double angle = Math.acos(Mth.clamp(Math.abs(straight.sample(straightHit).tangent().dot(diverging.sample(divergingHit).tangent())), -1.0, 1.0));
                if (angle >= Math.toRadians(1.0)) {
                    return new Crossing(straightHit, divergingHit, angle);
                }
            }

            a0 = a1;
        }

        return null;
    }

    private static double findBladeHeel(Path straight, Path diverging, RailModelRegistry.ProceduralJunction config, int divergingSide, Crossing crossing, double outgoingRenderLength) {
        double halfGauge = config.gauge() * 0.5;
        double high = Math.min(outgoingRenderLength - 0.2, Math.min(crossing.straightDistance(), crossing.divergingDistance()) - 0.45);
        double low = Math.max(0.5, Math.min(config.bladeLength(), high));
        double requiredSeparation = Math.max(config.railHeadWidth() + 0.002, config.railFootWidth() + 0.006);
        if (high < 0.5 || bladeSeparation(straight, diverging, halfGauge, divergingSide, high) < requiredSeparation) {
            return Double.NaN;
        }

        if (low == high) {
            return high;
        }

        RailGeometry.RailSample start = straight.sample(0.0);
        RailGeometry.RailSample otherStart = diverging.sample(0.0);
        double startSeparation = Math.max(railSeparation(start, otherStart, divergingSide * halfGauge, divergingSide), railSeparation(otherStart, start, -divergingSide * halfGauge, -divergingSide));
        boolean requireClearance = hasBladeClearance(straight, diverging, config, divergingSide, startSeparation, high);
        if (bladeSeparation(straight, diverging, halfGauge, divergingSide, low) >= requiredSeparation
                && (!requireClearance || hasBladeClearance(straight, diverging, config, divergingSide, startSeparation, low))) {
            return low;
        }

        for (int i = 0; i < 32; i++) {
            double middle = (low + high) * 0.5;
            if (bladeSeparation(straight, diverging, halfGauge, divergingSide, middle) >= requiredSeparation
                    && (!requireClearance || hasBladeClearance(straight, diverging, config, divergingSide, startSeparation, middle))) {
                high = middle;
            } else {
                low = middle;
            }
        }

        return high;
    }

    public static int sampleCount(double length) {
        return Math.max(1, Mth.ceil(length / railSampleStep));
    }

    public static double bladeHeadScale(RailModelRegistry.ProceduralJunction config, double distance, double endDistance) {
        double taperLength = Math.max(0.1, Math.min(config.bladeTaperLength(), endDistance));
        return Mth.lerp(Mth.smoothstep(Mth.clamp(distance / taperLength, 0.0, 1.0)), 0.025, 1.0);
    }

    public static double openBladeOffset(RailModelRegistry.ProceduralJunction config, double startSeparation, double progress) {
        double startOffset = Math.max(0.0, config.railHeadWidth() * 0.5 * (1.0 + 0.025) + config.bladeOpenGap() - startSeparation);
        double reverse = 1.0 - progress;
        return startOffset * reverse * reverse * (1.0 + progress * 0.5);
    }

    public static double bladeClearance(RailModelRegistry.ProceduralJunction config) {
        return Math.min(config.bladeOpenGap(), Math.min(config.flangewayWidth(), Math.max(0.0, config.railFootWidth() - config.railHeadWidth())));
    }

    private static boolean hasBladeClearance(Path straight, Path diverging, RailModelRegistry.ProceduralJunction config, int divergingSide, double startSeparation, double endDistance) {
        double halfGauge = config.gauge() * 0.5;
        double clearance = bladeClearance(config);
        int count = sampleCount(endDistance);
        for (int i = 1; i <= count; i++) {
            double distance = endDistance * i / count;
            double separation = bladeSeparation(straight, diverging, halfGauge, divergingSide, distance);
            double requiredSeparation = config.railHeadWidth() * 0.5 * (1.0 + bladeHeadScale(config, distance, endDistance)) + clearance;
            if (separation + openBladeOffset(config, startSeparation, (double) i / count) < requiredSeparation) {
                return false;
            }
        }

        return true;
    }

    private static double bladeSeparation(Path straight, Path diverging, double halfGauge, int divergingSide, double distance) {
        RailGeometry.RailSample a = straight.sample(distance);
        RailGeometry.RailSample b = diverging.sample(distance);
        return Math.min(railSeparation(a, b, divergingSide * halfGauge, divergingSide), railSeparation(b, a, -divergingSide * halfGauge, -divergingSide));
    }

    public static double railSeparation(RailGeometry.RailSample blade, RailGeometry.RailSample stock, double railOffset, int side) {
        Vec3 right = rightDirection(blade.tangent());
        return side * offset(stock, railOffset).subtract(blade.position().add(right.scale(railOffset))).dot(right);
    }

    private static Hit intersect(Vec3 a0, Vec3 a1, Vec3 b0, Vec3 b1) {
        if (Math.max(a0.x, a1.x) < Math.min(b0.x, b1.x) || Math.min(a0.x, a1.x) > Math.max(b0.x, b1.x) || Math.max(a0.z, a1.z) < Math.min(b0.z, b1.z) || Math.min(a0.z, a1.z) > Math.max(b0.z, b1.z)) {
            return null;
        }

        double ax = a1.x - a0.x;
        double az = a1.z - a0.z;
        double bx = b1.x - b0.x;
        double bz = b1.z - b0.z;
        double denominator = ax * bz - az * bx;
        if (Math.abs(denominator) < 1.0e-9) {
            return null;
        }

        double dx = b0.x - a0.x;
        double dz = b0.z - a0.z;
        double distance = (dx * bz - dz * bx) / denominator;
        double otherDistance = (dx * az - dz * ax) / denominator;
        return distance < 0.0 || distance > 1.0 || otherDistance < 0.0 || otherDistance > 1.0 ? null : new Hit(distance, otherDistance);
    }

    private static double alignment(Path path, Vec3 origin, Vec3 axis) {
        Vec3 direction = path.sample(Math.min(2.0, path.length())).position().subtract(origin);
        return flatten(direction).dot(axis);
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

    private static void trim(Map<Long, SegmentTrim> trims, Path path, double amount) {
        long key = RailSegmentIndex.pairKey(path.segment().startPos(), path.segment().endPos());
        SegmentTrim previous = trims.getOrDefault(key, SegmentTrim.NONE);
        trims.put(key, path.fromStart() ? new SegmentTrim(Math.max(previous.start(), amount), previous.end()) : new SegmentTrim(previous.start(), Math.max(previous.end(), amount)));
    }

    public record Frame(List<Layout> layouts, Map<Long, SegmentTrim> trims) {
        private static final Frame EMPTY = new Frame(List.of(), Map.of());

        public SegmentTrim trim(RailSegment segment) {
            return trims.getOrDefault(RailSegmentIndex.pairKey(segment.startPos(), segment.endPos()), SegmentTrim.NONE);
        }
    }

    public record SegmentTrim(double start, double end) {
        private static final SegmentTrim NONE = new SegmentTrim(0.0, 0.0);
    }

    public record Layout(ResourceLocation modelId, RailModelRegistry.ProceduralJunction config, Vec3 origin, Path stem, Path straight, Path diverging, int divergingSide, Crossing crossing, double stemRenderLength, double outgoingRenderLength, double bladeHeelDistance, boolean divergingSelected) {
        private Layout selected(boolean divergingSelected) {
            return new Layout(modelId, config, origin, stem, straight, diverging, divergingSide, crossing, stemRenderLength, outgoingRenderLength, bladeHeelDistance, divergingSelected);
        }
    }

    public record Path(RailSegment segment, RailTrace trace, RailGeometry.RailCant cant, boolean fromStart) {
        private double length() {
            return trace.length();
        }

        private boolean hasCant(double distance) {
            if (cant.isFlat()) {
                return false;
            }

            double startDistance = fromStart ? 0.0 : trace.length();
            double endDistance = fromStart ? distance : trace.length() - distance;
            return trace.sampleAtDistance(startDistance, cant).rollRadians() != 0.0f || trace.sampleAtDistance(endDistance, cant).rollRadians() != 0.0f;
        }

        public RailGeometry.RailSample sample(double distance) {
            RailGeometry.RailSample sample = trace.sampleAtDistance(fromStart ? distance : trace.length() - distance);
            return fromStart ? sample : new RailGeometry.RailSample(sample.position(), sample.tangent().scale(-1.0));
        }
    }

    public record Crossing(double straightDistance, double divergingDistance, double angleRadians) {}
    private record LayoutKey(BlockPos anchor, Direction facing, ResourceLocation modelId, List<RailSegment> segments) {}
    private record Hit(double a, double b) {}
}
