package com.dooji.jrm.rail.block;

import com.dooji.jrm.registry.JRMBlockEntities;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import org.jetbrains.annotations.Nullable;

public class DirectionalSpeedLimitSignBlock extends AbstractSpeedLimitSignBlock {
    public DirectionalSpeedLimitSignBlock(Properties properties) {
        super(properties);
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
