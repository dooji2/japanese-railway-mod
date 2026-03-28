package com.dooji.jrm.rail.block;

import com.dooji.jrm.registry.JRMBlockEntities;
import com.dooji.jrm.rail.RailSegmentRegistry;
import com.dooji.jrm.scenario.ScenarioLinkMarkerRegistry;
import com.dooji.jrm.speed.SpeedLimitMarker;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.state.BlockState;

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
        ScenarioLinkMarkerRegistry.LinkMarker linkMarker = ScenarioLinkMarkerRegistry.get(level).findByLinkedBlockPos(worldPosition);
        if (linkMarker == null) {
            return;
        }

        int direction = RailSegmentRegistry.computeSignDirection(linkMarker.point().railSegment(), linkMarker.point().distanceAlong(), getPlacementYaw());
        SpeedLimitMarker marker = new SpeedLimitMarker(linkMarker.point().distanceAlong(), getSpeedLimit(), direction, worldPosition);
        registry.addMarker(linkMarker.point().railSegment(), marker);
    }
}
