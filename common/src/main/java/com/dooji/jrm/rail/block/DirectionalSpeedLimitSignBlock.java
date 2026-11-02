package com.dooji.jrm.rail.block;

import com.dooji.jrm.registry.JRMBlockEntities;
import com.dooji.jrm.registry.JRMItems;
import net.minecraft.core.BlockPos;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.ItemInteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import org.jetbrains.annotations.Nullable;

public class DirectionalSpeedLimitSignBlock extends AbstractSpeedLimitSignBlock {
    public DirectionalSpeedLimitSignBlock(Properties properties) {
        super(properties);
    }

    @Override
    protected ItemInteractionResult useItemOn(ItemStack stack, BlockState state, Level level, BlockPos blockPos, Player player, InteractionHand hand, BlockHitResult hitResult) {
        return stack.is(JRMItems.wrench) ? ItemInteractionResult.SKIP_DEFAULT_BLOCK_INTERACTION : super.useItemOn(stack, state, level, blockPos, player, hand, hitResult);
    }

    @Override
    protected BlockEntityType<? extends AbstractSpeedLimitSignBlockEntity> getBlockEntityType() {
        return JRMBlockEntities.directionalSpeedLimitSign;
    }

    @Override
    public @Nullable BlockEntity newBlockEntity(BlockPos blockPos, BlockState state) {
        return new DirectionalSpeedLimitSignBlockEntity(blockPos, state);
    }
}
