package com.dooji.jrm.rail.block;

import com.dooji.jrm.registry.JRMBlockEntities;
import com.dooji.jrm.rail.RailHit;
import com.dooji.jrm.rail.RailSegmentIndex;
import com.dooji.jrm.rail.RailSegmentRegistry;
import com.dooji.jrm.speed.SpeedLimitMarker;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

public class DirectionalSpeedLimitSignBlockEntity extends AbstractSpeedLimitSignBlockEntity {
    public DirectionalSpeedLimitSignBlockEntity(BlockPos blockPos, BlockState state) {
        super(JRMBlockEntities.directionalSpeedLimitSign, blockPos, state);
    }

    @Override
    public void updateRailNetwork() {
        if (level == null || level.isClientSide) {
            return;
        }

        RailSegmentRegistry registry = RailSegmentRegistry.get(level);
        registry.removeMarkersForSign(worldPosition);
        RailHit railHit = RailSegmentIndex.get(level).findNearest(level, Vec3.atCenterOf(worldPosition), signMaxDistance);
        if (railHit == null) {
            return;
        }

        int direction = RailSegmentRegistry.computeSignDirection(railHit.railSegment(), railHit.bestDistanceAlong(), getPlacementYaw());
        SpeedLimitMarker marker = new SpeedLimitMarker(railHit.bestDistanceAlong(), getSpeedLimit(), direction, worldPosition);
        registry.addMarker(railHit.railSegment(), marker);
    }
}
