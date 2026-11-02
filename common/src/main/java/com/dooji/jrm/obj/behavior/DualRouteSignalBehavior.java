package com.dooji.jrm.obj.behavior;

import com.dooji.jrm.network.ScenarioMapPushManager;
import com.dooji.jrm.obj.ObjModelBlockEntity;
import com.dooji.jrm.obj.ObjSignalBlock;
import com.dooji.jrm.signal.RailSignalRegistry;
import net.minecraft.world.level.Level;

public class DualRouteSignalBehavior extends SignalBehavior {
    private static final int forwardHeadOffset = 3;
    private static final int divergingHeadOffset = 0;

    public DualRouteSignalBehavior(ObjSignalBlock signalBlock) {
        super(signalBlock);
    }

    @Override
    public RailSignalRegistry.SignalRouteAspects signalAspects(ObjModelBlockEntity blockEntity) {
        return new RailSignalRegistry.SignalRouteAspects(headAspect(blockEntity, forwardHeadOffset), headAspect(blockEntity, divergingHeadOffset));
    }

    @Override
    public void tickServer(ObjModelBlockEntity blockEntity) {
        Level level = blockEntity.getLevel();
        if (level == null || level.isClientSide) {
            return;
        }

        ensureSignalRegistered(blockEntity);

        RailSignalRegistry.SignalRouteAspects nextAspects = RailSignalRegistry.get(level).getRouteAspects(level, blockEntity.getBlockPos());
        boolean changed = false;
        changed |= applyHeadAspect(blockEntity, forwardHeadOffset, nextAspects.forwardAspect());
        changed |= applyHeadAspect(blockEntity, divergingHeadOffset, nextAspects.divergingAspect());

        if (changed) {
            ScenarioMapPushManager.markDirty(level);
            blockEntity.syncToClient();
        }
    }
}
