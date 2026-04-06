package com.dooji.jrm.obj;

import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;

public class SignStandBlock extends ObjModelBlock {
    public SignStandBlock(Properties properties, ResourceLocation modelId, float modelScale, String anchorPartPrefix, boolean anchorToFloor, boolean autoFitToBlock) {
        super(properties, modelId, modelScale, anchorPartPrefix, anchorToFloor, autoFitToBlock, PlacementMode.SNAP_ATTACHMENT);
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos blockPos, Player player, BlockHitResult hitResult) {
        if (!level.isClientSide && player instanceof ServerPlayer serverPlayer && level.getBlockEntity(blockPos) instanceof ObjModelBlockEntity blockEntity && blockEntity.isStationSign()) {
            serverPlayer.openMenu(blockEntity);
        }

        return InteractionResult.sidedSuccess(level.isClientSide);
    }
}
