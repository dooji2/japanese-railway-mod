package com.dooji.jrm.obj;

import com.dooji.jrm.obj.behavior.ObjBlockBehavior;
import com.dooji.jrm.obj.behavior.RailwayPidsBehavior;

import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.core.BlockPos;
import net.minecraft.world.phys.BlockHitResult;

public class RailwayPidsBlock extends ObjModelBlock {
    public RailwayPidsBlock(Properties properties, ResourceLocation modelId, float modelScale, String anchorPartPrefix, boolean anchorToFloor, boolean autoFitToBlock) {
        super(properties, modelId, modelScale, anchorPartPrefix, anchorToFloor, autoFitToBlock, PlacementMode.SNAP_ATTACHMENT);
    }

    @Override
    public ObjBlockBehavior createBehavior() {
        return new RailwayPidsBehavior();
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos blockPos, Player player, BlockHitResult hitResult) {
        if (!level.isClientSide && player instanceof ServerPlayer serverPlayer && level.getBlockEntity(blockPos) instanceof ObjModelBlockEntity blockEntity && blockEntity.isRailwayPids()) {
            serverPlayer.openMenu(blockEntity);
        }

        return InteractionResult.sidedSuccess(level.isClientSide);
    }
}
