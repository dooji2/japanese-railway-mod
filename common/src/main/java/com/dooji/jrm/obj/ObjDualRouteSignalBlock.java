package com.dooji.jrm.obj;

import com.dooji.jrm.obj.behavior.DualRouteSignalBehavior;
import com.dooji.jrm.obj.behavior.ObjBlockBehavior;
import net.minecraft.resources.ResourceLocation;

public class ObjDualRouteSignalBlock extends ObjSignalBlock {
    public ObjDualRouteSignalBlock(
            Properties properties, ResourceLocation modelId, float modelScale, String anchorPartPrefix,
            boolean anchorToFloor, boolean autoFitToBlock, String[] ledPartNames, int[] ledColors,
            boolean tintOffWhenOff, int offTintColor
    ) {
        super(
                properties, modelId, modelScale, anchorPartPrefix,
                anchorToFloor, autoFitToBlock, ledPartNames, ledColors,
                tintOffWhenOff, offTintColor
        );
    }

    @Override
    public ObjBlockBehavior createBehavior() {
        return new DualRouteSignalBehavior(this);
    }
}
