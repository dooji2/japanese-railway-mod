package com.dooji.jrm.network;

import com.dooji.jrm.rail.RailNetworkRegistry;
import com.dooji.jrm.rail.RailSegment;
import com.dooji.jrm.rail.RailSegmentIndex;
import net.minecraft.world.level.Level;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

public final class RailSegmentsSync {
    private RailSegmentsSync() {
    }

    public static RailSegmentsSyncPayload build(Level level, RailSegmentsSubscriptionPayload request) {
        RailNetworkRegistry networkRegistry = RailNetworkRegistry.get(level);
        List<RailSegment> railSegments = new ArrayList<>(networkRegistry.getSegments(
                request.minX(),
                request.maxX(),
                request.minY(),
                request.maxY(),
                request.minZ(),
                request.maxZ()
        ));

        railSegments.sort(Comparator
                .comparingLong((RailSegment railSegment) -> RailSegmentIndex.pairKey(railSegment.startPos(), railSegment.endPos()))
                .thenComparingLong(railSegment -> railSegment.startPos().asLong())
                .thenComparingLong(railSegment -> railSegment.endPos().asLong()));

        List<RailSegmentsSyncPayload.SegmentData> syncedSegments = new ArrayList<>(railSegments.size());
        for (RailSegment railSegment : railSegments) {
            syncedSegments.add(new RailSegmentsSyncPayload.SegmentData(
                    railSegment,
                    networkRegistry.getModelId(railSegment),
                    networkRegistry.getRailHeight(railSegment),
                    networkRegistry.isElectrified(railSegment),
                    networkRegistry.getCant(railSegment)
            ));
        }

        return new RailSegmentsSyncPayload(
                request.minX(),
                request.maxX(),
                request.minY(),
                request.maxY(),
                request.minZ(),
                request.maxZ(),
                syncedSegments
        );
    }
}
