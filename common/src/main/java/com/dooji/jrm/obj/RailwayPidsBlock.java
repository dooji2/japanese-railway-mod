package com.dooji.jrm.obj;

import com.dooji.jrm.network.OpenModelPickerScreenPayload;
import com.dooji.jrm.obj.behavior.ObjBlockBehavior;
import com.dooji.jrm.obj.behavior.RailwayPidsBehavior;
import com.dooji.jrm.platform.Services;
import com.dooji.jrm.registry.JRMItems;

import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.ItemInteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.core.BlockPos;
import net.minecraft.world.phys.BlockHitResult;

public class RailwayPidsBlock extends ObjModelBlock {
    public RailwayPidsBlock(Properties properties, ResourceLocation modelId, float modelScale, String anchorPartPrefix, boolean anchorToFloor, boolean autoFitToBlock) {
        super(properties, modelId, modelScale, anchorPartPrefix, anchorToFloor, autoFitToBlock, PlacementMode.SNAP_ATTACHMENT);
    }

    public static ObjModelBlockEntity modelPickerTarget(ServerPlayer player, BlockPos blockPos) {
        if (!player.canInteractWithBlock(blockPos, 1.0) || player.serverLevel().getChunkSource().getChunkNow(blockPos.getX() >> 4, blockPos.getZ() >> 4) == null) {
            return null;
        }

        return player.serverLevel().getBlockEntity(blockPos) instanceof ObjModelBlockEntity blockEntity && blockEntity.isRailwayPids() ? blockEntity : null;
    }

    @Override
    public ObjBlockBehavior createBehavior() {
        return new RailwayPidsBehavior();
    }

    @Override
    protected ItemInteractionResult useItemOn(ItemStack stack, BlockState state, Level level, BlockPos blockPos, Player player, InteractionHand hand, BlockHitResult hitResult) {
        if (!stack.is(JRMItems.wrench)) {
            return super.useItemOn(stack, state, level, blockPos, player, hand, hitResult);
        }

        if (level.isClientSide) {
            Services.PLATFORM.sendToServer(OpenModelPickerScreenPayload.forPids(blockPos));
        }

        return ItemInteractionResult.sidedSuccess(level.isClientSide);
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos blockPos, Player player, BlockHitResult hitResult) {
        if (!level.isClientSide && player instanceof ServerPlayer serverPlayer && level.getBlockEntity(blockPos) instanceof ObjModelBlockEntity blockEntity) {
            serverPlayer.openMenu(blockEntity);
        }

        return InteractionResult.sidedSuccess(level.isClientSide);
    }
}
