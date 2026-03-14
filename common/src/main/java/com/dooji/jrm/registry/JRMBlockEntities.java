package com.dooji.jrm.registry;

import com.dooji.jrm.obj.ObjModelBlockEntity;
import com.dooji.jrm.rail.RailNodeBlockEntity;
import com.dooji.jrm.rail.block.DirectionalSpeedLimitSignBlockEntity;
import com.dooji.jrm.rail.block.SpeedLimitSignBlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityType;

public class JRMBlockEntities {
    public static BlockEntityType<RailNodeBlockEntity> railNode;
    public static BlockEntityType<SpeedLimitSignBlockEntity> speedLimitSign;
    public static BlockEntityType<DirectionalSpeedLimitSignBlockEntity> directionalSpeedLimitSign;
    public static BlockEntityType<ObjModelBlockEntity> objModel;

    public static void setRailNode(BlockEntityType<RailNodeBlockEntity> type) {
        if (railNode == null) {
            railNode = type;
        }
    }

    public static void setSpeedLimitSign(BlockEntityType<SpeedLimitSignBlockEntity> type) {
        if (speedLimitSign == null) {
            speedLimitSign = type;
        }
    }

    public static void setDirectionalSpeedLimitSign(BlockEntityType<DirectionalSpeedLimitSignBlockEntity> type) {
        if (directionalSpeedLimitSign == null) {
            directionalSpeedLimitSign = type;
        }
    }

    public static void setObjModel(BlockEntityType<ObjModelBlockEntity> type) {
        if (objModel == null) {
            objModel = type;
        }
    }
}
