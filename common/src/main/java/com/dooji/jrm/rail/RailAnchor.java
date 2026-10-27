package com.dooji.jrm.rail;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

public record RailAnchor(BlockPos startPos, BlockPos endPos, Direction startFacing, Direction endFacing, double distanceAlong) {
    public RailAnchor(RailSegment railSegment, double distanceAlong) {
        this(railSegment.startPos(), railSegment.endPos(), railSegment.startFacing(), railSegment.endFacing(), distanceAlong);
    }

    public RailSegment railSegment() {
        return new RailSegment(startPos, endPos, startFacing, endFacing);
    }

    public Vec3 position(Level level) {
        RailSegment railSegment = railSegment();
        return RailTrace.cached(railSegment).sampleAtDistance(distanceAlong, RailNodeBlockEntity.getSegmentCant(level, railSegment)).position();
    }

    public void save(CompoundTag tag) {
        tag.putLong("Start", startPos.asLong());
        tag.putLong("End", endPos.asLong());
        tag.putInt("StartDir", startFacing.get3DDataValue());
        tag.putInt("EndDir", endFacing.get3DDataValue());
        tag.putDouble("Distance", distanceAlong);
    }

    public static RailAnchor load(CompoundTag tag) {
        if (!tag.contains("Start") || !tag.contains("End")) {
            return null;
        }

        BlockPos start = BlockPos.of(tag.getLong("Start"));
        BlockPos end = BlockPos.of(tag.getLong("End"));
        Direction startDir = Direction.from3DDataValue(tag.getInt("StartDir"));
        Direction endDir = Direction.from3DDataValue(tag.getInt("EndDir"));
        double distance = tag.getDouble("Distance");
        return new RailAnchor(start, end, startDir, endDir, distance);
    }
}
