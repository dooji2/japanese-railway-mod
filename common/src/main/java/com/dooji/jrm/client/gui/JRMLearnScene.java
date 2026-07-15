package com.dooji.jrm.client.gui;

import com.dooji.jrm.obj.ObjModelBlock;
import com.dooji.jrm.obj.ObjModelBlockEntity;
import com.dooji.trace.TraceScene;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;

public class JRMLearnScene extends TraceScene {
    private final List<ObjSceneBlock> objBlocks = new ArrayList<>();

    @Override
    public JRMLearnScene placeBlock(BlockPos blockPos, BlockState state, Component message) {
        super.placeBlock(blockPos, state, message);
        if (!(state.getBlock() instanceof ObjModelBlock modelBlock)) {
            return this;
        }

        ObjModelBlockEntity blockEntity = modelBlock.newBlockEntity(blockPos, state);
        objBlocks.add(new ObjSceneBlock(duration(), blockPos, blockEntity));
        Direction facing = state.getValue(BlockStateProperties.HORIZONTAL_FACING);
        if (modelBlock.placementMode() == ObjModelBlock.PlacementMode.SNAP_ATTACHMENT) {
            ObjModelBlockEntity.AttachFace attachFace = switch (state.getValue(BlockStateProperties.ATTACH_FACE)) {
                case FLOOR -> ObjModelBlockEntity.AttachFace.FLOOR;
                case CEILING -> ObjModelBlockEntity.AttachFace.CEILING;
                case WALL -> ObjModelBlockEntity.AttachFace.WALL;
            };

            blockEntity.setPlacement(attachFace, facing.toYRot());
        } else {
            blockEntity.setPlacementYaw(facing.toYRot());
        }

        return this;
    }

    @Override
    public JRMLearnScene pointAt(Vec3 target, Component message) {
        super.pointAt(target, message);
        return this;
    }

    @Override
    public JRMLearnScene idle(int ticks) {
        super.idle(ticks);
        return this;
    }

    @Override
    protected void renderEntityBlock(GuiGraphics guiGraphics, SceneBlock block) {
        for (ObjSceneBlock objBlock : objBlocks) {
            if (objBlock.time() == block.time() && objBlock.blockPos().equals(block.blockPos()) && objBlock.blockEntity().getBlockState().equals(block.state())) {
                JRMLearnSceneRenderer.renderObjBlock(guiGraphics, objBlock.blockPos(), objBlock.blockEntity());
                return;
            }
        }
    }

    private record ObjSceneBlock(int time, BlockPos blockPos, ObjModelBlockEntity blockEntity) {}
}
