package com.dooji.jrm.client.gui;

import com.dooji.jrm.client.model.RailModelRegistry;
import com.dooji.jrm.client.render.ProceduralJunctionGeometry;
import com.dooji.jrm.obj.ObjModelBlock;
import com.dooji.jrm.obj.ObjModelBlockEntity;
import com.dooji.jrm.rail.RailLinkManager;
import com.dooji.jrm.rail.RailNetworkRegistry;
import com.dooji.jrm.rail.RailNodeBlockEntity;
import com.dooji.jrm.rail.RailSegment;
import com.dooji.trace.TraceScene;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;

import java.util.List;

public class JRMLearnScene extends TraceScene {
    private List<RailSegment> railLinks;
    RailNetworkRegistry railNetwork;
    private RailModelRegistry.RailModel junctionRailModel;
    private ProceduralJunctionGeometry.Frame junctionFrame;

    @Override
    protected void setBlock(BlockPos blockPos, BlockState state, CompoundTag tag) {
        BlockEntity previous = getBlockEntity(blockPos);
        super.setBlock(blockPos, state, tag);
        if (previous instanceof RailNodeBlockEntity node) {
            BlockEntity replacement = getBlockEntity(blockPos);
            for (BlockPos link : node.getLinkPositions()) {
                if (!(replacement instanceof RailNodeBlockEntity other && other.hasLink(link))) {
                    RailLinkManager.removeLink(level(), link, blockPos);
                }
            }
        }
    }

    @Override
    protected void blockUpdated() {
        railLinks = null;
        junctionFrame = null;
    }

    public List<RailSegment> railLinks() {
        if (railLinks != null) {
            return railLinks;
        }

        railNetwork = new RailNetworkRegistry();
        for (SceneBlock block : blocks()) {
            if (block.blockEntity() instanceof RailNodeBlockEntity) {
                railNetwork.refreshNode(level(), block.blockPos());
            }
        }

        railLinks = railNetwork.allSegments();
        return railLinks;
    }

    ProceduralJunctionGeometry.Frame junctionFrame() {
        RailModelRegistry.RailModel railModel = RailModelRegistry.getDefault();
        if (junctionFrame == null || railModel != junctionRailModel) {
            List<RailSegment> segments = railLinks();
            junctionRailModel = railModel;
            junctionFrame = ProceduralJunctionGeometry.collect(level(), railNetwork, segments);
        }

        return junctionFrame;
    }

    @Override
    protected void render(GuiGraphics guiGraphics) {
        JRMLearnSceneRenderer.render(guiGraphics, this);
    }

    @Override
    protected BlockEntity createBlockEntity(BlockPos blockPos, BlockState state) {
        BlockEntity blockEntity = super.createBlockEntity(blockPos, state);
        if (blockEntity instanceof ObjModelBlockEntity modelEntity && state.getBlock() instanceof ObjModelBlock modelBlock) {
            if (modelBlock.placementMode() == ObjModelBlock.PlacementMode.SNAP_ATTACHMENT) {
                modelEntity.setPlacement(state);
            } else {
                modelEntity.setPlacementYaw(state.getValue(BlockStateProperties.HORIZONTAL_FACING).toYRot());
            }
        }

        return blockEntity;
    }
}
