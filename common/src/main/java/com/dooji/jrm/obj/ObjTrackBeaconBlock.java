package com.dooji.jrm.obj;

import com.dooji.jrm.obj.behavior.BeaconBehavior;
import com.dooji.jrm.obj.behavior.ObjBlockBehavior;
import net.minecraft.resources.ResourceLocation;

public class ObjTrackBeaconBlock extends ObjModelBlock {
    public ObjTrackBeaconBlock(Properties properties, ResourceLocation modelId, float modelScale, String anchorPartPrefix, boolean anchorToFloor, boolean autoFitToBlock) {
        super(properties, modelId, modelScale, anchorPartPrefix, anchorToFloor, autoFitToBlock);
    }

    @Override
    public ObjBlockBehavior createBehavior() {
        return new BeaconBehavior();
    }
}
