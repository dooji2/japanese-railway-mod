package com.dooji.jrm.scenario;

import com.dooji.jrm.rail.RailAnchor;
import com.dooji.jrm.rail.RailGraph;
import com.dooji.jrm.rail.RailSegment;
import com.dooji.jrm.rail.RailTrace;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;

import java.util.ArrayList;
import java.util.List;

public final class ScenarioMarkerPaths {
    private ScenarioMarkerPaths() {
    }

    public static void saveRailSegment(CompoundTag tag, RailSegment railSegment) {
        tag.putLong("StartPos", railSegment.startPos().asLong());
        tag.putLong("EndPos", railSegment.endPos().asLong());
        tag.putInt("StartFacing", railSegment.startFacing().ordinal());
        tag.putInt("EndFacing", railSegment.endFacing().ordinal());
    }

    public static RailSegment loadRailSegment(CompoundTag tag) {
        return new RailSegment(BlockPos.of(tag.getLong("StartPos")), BlockPos.of(tag.getLong("EndPos")), Direction.values()[tag.getInt("StartFacing")], Direction.values()[tag.getInt("EndFacing")]);
    }

    public static ListTag savePathSections(List<PathSection> pathSections) {
        ListTag sectionList = new ListTag();
        for (PathSection pathSection : pathSections) {
            CompoundTag sectionTag = new CompoundTag();
            saveRailSegment(sectionTag, pathSection.railSegment());
            sectionTag.putDouble("StartDistance", pathSection.startDistanceAlong());
            sectionTag.putDouble("EndDistance", pathSection.endDistanceAlong());
            sectionList.add(sectionTag);
        }

        return sectionList;
    }

    public static List<PathSection> loadPathSections(ListTag sectionList) {
        List<PathSection> pathSections = new ArrayList<>();
        for (int sectionIndex = 0; sectionIndex < sectionList.size(); sectionIndex++) {
            CompoundTag sectionTag = sectionList.getCompound(sectionIndex);
            pathSections.add(new PathSection(loadRailSegment(sectionTag), sectionTag.getDouble("StartDistance"), sectionTag.getDouble("EndDistance")));
        }

        return pathSections;
    }

    public static Double resolveDistanceAlong(RailSegment referenceSegment, SegmentPoint point) {
        if (referenceSegment == null || point == null || point.railSegment() == null) {
            return null;
        }

        RailSegment pointSegment = point.railSegment();
        if (referenceSegment.startPos().equals(pointSegment.startPos())
                && referenceSegment.endPos().equals(pointSegment.endPos())
                && referenceSegment.startFacing() == pointSegment.startFacing()
                && referenceSegment.endFacing() == pointSegment.endFacing()) {
            return point.distanceAlong();
        }

        return null;
    }

    public static boolean contains(List<PathSection> pathSections, RailAnchor railAnchor, double tolerance) {
        if (railAnchor == null || pathSections == null || pathSections.isEmpty()) {
            return false;
        }

        for (PathSection pathSection : pathSections) {
            if (!RailGraph.sameSegment(railAnchor.railSegment(), pathSection.railSegment())) {
                continue;
            }

            double distanceAlong = railAnchor.distanceAlong();
            if (!pathSection.railSegment().startPos().equals(railAnchor.startPos())) {
                RailTrace railTrace = RailTrace.build(pathSection.railSegment(), RailTrace.sampleCount(pathSection.railSegment()));
                distanceAlong = railTrace.length() - distanceAlong;
            }

            double minDistance = Math.min(pathSection.startDistanceAlong(), pathSection.endDistanceAlong()) - tolerance;
            double maxDistance = Math.max(pathSection.startDistanceAlong(), pathSection.endDistanceAlong()) + tolerance;
            if (distanceAlong >= minDistance && distanceAlong <= maxDistance) {
                return true;
            }
        }

        return false;
    }

    public record SegmentPoint(RailSegment railSegment, double distanceAlong) {
        public RailAnchor toAnchor() {
            return new RailAnchor(railSegment, distanceAlong);
        }
    }
    public record PathSection(RailSegment railSegment, double startDistanceAlong, double endDistanceAlong) {}
}
