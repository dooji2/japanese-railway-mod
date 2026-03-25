package com.dooji.jrm.rail;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.ItemInteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.DirectionProperty;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.jetbrains.annotations.Nullable;

public class RailNodeBlock extends Block implements EntityBlock {
    public static final DirectionProperty facing = BlockStateProperties.HORIZONTAL_FACING;
    public static final BooleanProperty connected = BooleanProperty.create("connected");
    private static final VoxelShape shape = Block.box(0, 0, 0, 16, 2, 16);

    public RailNodeBlock(Properties properties) {
        super(properties);
        registerDefaultState(stateDefinition.any()
                .setValue(facing, Direction.SOUTH)
                .setValue(connected, false));
    }

    @Override
    public BlockState getStateForPlacement(BlockPlaceContext context) {
        return defaultBlockState().setValue(facing, context.getHorizontalDirection());
    }

    @Override
    public BlockState rotate(BlockState state, Rotation rotation) {
        return state.setValue(facing, rotation.rotate(state.getValue(facing)));
    }

    @Override
    public BlockState mirror(BlockState state, Mirror mirror) {
        return state.rotate(mirror.getRotation(state.getValue(facing)));
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(facing, connected);
    }

    @Override
    public VoxelShape getShape(BlockState state, BlockGetter level, BlockPos blockPos, CollisionContext context) {
        return shape;
    }

    @Override
    public VoxelShape getCollisionShape(BlockState state, BlockGetter level, BlockPos blockPos, CollisionContext context) {
        return shape;
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos blockPos, Player player, BlockHitResult hitResult) {
        handleUse(level, blockPos, player);
        return InteractionResult.sidedSuccess(level.isClientSide);
    }

    @Override
    protected ItemInteractionResult useItemOn(ItemStack stack, BlockState state, Level level, BlockPos blockPos, Player player, InteractionHand hand, BlockHitResult hitResult) {
        handleUse(level, blockPos, player);
        return ItemInteractionResult.sidedSuccess(level.isClientSide);
    }

    private void handleUse(Level level, BlockPos blockPos, Player player) {
        if (!level.isClientSide && player instanceof ServerPlayer serverPlayer) {
            RailLinkManager.handleUse((ServerLevel) level, blockPos, serverPlayer, player.isShiftKeyDown());
        }
    }

    @Override
    protected void onPlace(BlockState state, Level level, BlockPos blockPos, BlockState oldState, boolean isMoving) {
        super.onPlace(state, level, blockPos, oldState, isMoving);
        if (!level.isClientSide) {
            RailNetworkRegistry.get(level).syncJunctionInput(level, blockPos);
        }
    }

    @Override
    protected void neighborChanged(BlockState state, Level level, BlockPos blockPos, Block block, BlockPos fromPos, boolean isMoving) {
        super.neighborChanged(state, level, blockPos, block, fromPos, isMoving);
        if (!level.isClientSide) {
            RailNetworkRegistry.get(level).syncJunctionInput(level, blockPos);
        }
    }

    @Override
    public void onRemove(BlockState state, Level level, BlockPos blockPos, BlockState newState, boolean isMoving) {
        if (!level.isClientSide && state.getBlock() != newState.getBlock() && level instanceof ServerLevel serverLevel) {
            RailLinkManager.unlink(serverLevel, blockPos);
        }
        
        super.onRemove(state, level, blockPos, newState, isMoving);
    }

    @Override
    public @Nullable BlockEntity newBlockEntity(BlockPos blockPos, BlockState state) {
        return new RailNodeBlockEntity(blockPos, state);
    }
}
