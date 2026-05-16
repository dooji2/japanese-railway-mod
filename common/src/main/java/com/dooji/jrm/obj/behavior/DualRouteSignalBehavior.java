package com.dooji.jrm.obj.behavior;

import com.dooji.jrm.network.ScenarioMapPushManager;
import com.dooji.jrm.obj.ObjModelBlockEntity;
import com.dooji.jrm.obj.ObjSignalBlock;
import com.dooji.jrm.signal.RailSignalRegistry;
import com.dooji.jrm.signal.SignalAspect;
import net.minecraft.world.level.Level;

public class DualRouteSignalBehavior extends SignalBehavior {
    private SignalAspect forwardAspect;
    private SignalAspect divergingAspect;

    public DualRouteSignalBehavior(ObjSignalBlock signalBlock) {
        super(signalBlock);
    }

    @Override
    public void tickServer(ObjModelBlockEntity blockEntity) {
        Level level = blockEntity.getLevel();
        if (level == null || level.isClientSide) {
            return;
        }

        ensureSignalRegistered(blockEntity);

        RailSignalRegistry.SignalRouteAspects nextAspects = RailSignalRegistry.get(level).getRouteAspects(level, blockEntity.getBlockPos());
        SignalAspect nextForwardAspect = nextAspects.forwardAspect();
        SignalAspect nextDivergingAspect = nextAspects.divergingAspect();
        if (nextForwardAspect == forwardAspect && nextDivergingAspect == divergingAspect) {
            return;
        }

        forwardAspect = nextForwardAspect;
        divergingAspect = nextDivergingAspect;
        ScenarioMapPushManager.markDirty(level);

        boolean changed = false;
        changed |= applyHeadAspect(blockEntity, 0, forwardAspect);
        changed |= applyHeadAspect(blockEntity, 3, divergingAspect);

        if (changed) {
            blockEntity.syncToClient();
        }
    }
}
