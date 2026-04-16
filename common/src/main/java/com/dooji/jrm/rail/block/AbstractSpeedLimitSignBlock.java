package com.dooji.jrm.rail.block;

import com.dooji.jrm.network.ScriptSync;
import com.dooji.jrm.rail.RailSegmentRegistry;
import com.dooji.jrm.scenario.ScenarioLinkMarkerRegistry;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import org.jetbrains.annotations.Nullable;

public abstract class AbstractSpeedLimitSignBlock extends Block implements EntityBlock {
    protected AbstractSpeedLimitSignBlock(Properties properties) {
        super(properties);
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos blockPos, Player player, BlockHitResult hitResult) {
        if (!level.isClientSide && player instanceof ServerPlayer serverPlayer) {
            if (level.getBlockEntity(blockPos) instanceof AbstractSpeedLimitSignBlockEntity blockEntity) {
                serverPlayer.openMenu(blockEntity);
            }
        }
        return InteractionResult.sidedSuccess(level.isClientSide);
    }

    @Override
    public void onPlace(BlockState state, Level level, BlockPos blockPos, BlockState oldState, boolean isMoving) {
        if (!level.isClientSide && level.getBlockEntity(blockPos) instanceof AbstractSpeedLimitSignBlockEntity blockEntity) {
            blockEntity.updateRailNetwork();
        }
    }

    @Override
    public void setPlacedBy(Level level, BlockPos blockPos, BlockState state, LivingEntity placer, ItemStack stack) {
        super.setPlacedBy(level, blockPos, state, placer, stack);
        if (!level.isClientSide && level.getBlockEntity(blockPos) instanceof AbstractSpeedLimitSignBlockEntity blockEntity) {
            blockEntity.setPlacementYaw(placer.getYRot());
        }
    }

    @Override
    public void onRemove(BlockState state, Level level, BlockPos blockPos, BlockState newState, boolean isMoving) {
        if (!level.isClientSide && state.getBlock() != newState.getBlock()) {
            RailSegmentRegistry railSegmentRegistry = RailSegmentRegistry.get(level);
            boolean hadMarkers = !railSegmentRegistry.markerStatesForSign(blockPos).isEmpty();
            railSegmentRegistry.removeMarkersForSign(blockPos);
            ScenarioLinkMarkerRegistry.get(level).removeByLinkedBlockPos(blockPos);
            if (hadMarkers) {
                ScriptSync.broadcastTrack((ServerLevel) level);
            }
        }
        super.onRemove(state, level, blockPos, newState, isMoving);
    }

    @Override
    public @Nullable <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level level, BlockState state, BlockEntityType<T> type) {
        if (level.isClientSide) {
            return null;
        }

        BlockEntityType<? extends AbstractSpeedLimitSignBlockEntity> expected = getBlockEntityType();
        if (type != expected) {
            return null;
        }
        
        return (levelAtTick, blockPos, blockState, blockEntity) -> ((AbstractSpeedLimitSignBlockEntity) blockEntity).tickServer();
    }

    protected abstract BlockEntityType<? extends AbstractSpeedLimitSignBlockEntity> getBlockEntityType();
}
