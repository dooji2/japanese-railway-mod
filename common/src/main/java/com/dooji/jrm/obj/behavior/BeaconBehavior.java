package com.dooji.jrm.obj.behavior;

import com.dooji.jrm.obj.ObjModelBlockEntity;
import com.dooji.jrm.rail.RailAnchor;
import com.dooji.jrm.rail.RailBeaconRegistry;
import com.dooji.jrm.rail.RailHit;
import com.dooji.jrm.rail.RailSegment;
import com.dooji.jrm.rail.RailSegmentIndex;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

public class BeaconBehavior implements ObjBlockBehavior {
    private static final double searchRadius = 6.0;

    @Override
    public void onPlaced(ObjModelBlockEntity blockEntity, LivingEntity placer, ItemStack stack) {
        Level level = blockEntity.getLevel();
        if (level == null || level.isClientSide) {
            return;
        }

        Vec3 searchTarget = Vec3.atCenterOf(blockEntity.getBlockPos());
        RailHit railHit = RailSegmentIndex.get(level).findNearest(level, searchTarget, searchRadius);
        if (railHit == null) {
            return;
        }

        RailSegment railSegment = railHit.railSegment();
        RailAnchor railAnchor = new RailAnchor(railSegment.startPos(), railSegment.endPos(), railSegment.startFacing(), railSegment.endFacing(), railHit.bestDistanceAlong());

        blockEntity.setRailAnchor(railAnchor);
    }

    @Override
    public void onRailAnchorChanged(ObjModelBlockEntity blockEntity, @Nullable RailAnchor railAnchor) {
        Level level = blockEntity.getLevel();
        if (level == null || level.isClientSide) {
            return;
        }

        if (railAnchor != null) {
            RailBeaconRegistry.get(level).updateBeacon(level, blockEntity.getBlockPos(), railAnchor);
            return;
        }

        RailBeaconRegistry.get(level).removeBeacon(blockEntity.getBlockPos());
    }

    @Override
    public void onLevelSet(ObjModelBlockEntity blockEntity, Level level) {
        if (level.isClientSide) {
            return;
        }

        RailAnchor railAnchor = blockEntity.getRailAnchor();
        if (railAnchor != null) {
            RailBeaconRegistry.get(level).updateBeacon(level, blockEntity.getBlockPos(), railAnchor);
        }
    }

    @Override
    public void onRemoved(ObjModelBlockEntity blockEntity) {
        Level level = blockEntity.getLevel();
        if (level != null && !level.isClientSide) {
            RailBeaconRegistry.get(level).removeBeacon(blockEntity.getBlockPos());
        }
    }
}
