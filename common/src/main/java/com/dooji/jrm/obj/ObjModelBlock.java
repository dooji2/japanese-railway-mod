package com.dooji.jrm.obj;

import com.dooji.jrm.obj.behavior.NoBehavior;
import com.dooji.jrm.obj.behavior.ObjBlockBehavior;
import com.dooji.jrm.registry.JRMBlockEntities;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.jetbrains.annotations.Nullable;

public class ObjModelBlock extends Block implements EntityBlock {
    private final ResourceLocation modelId;
    private final float modelScale;
    private final String anchorPartPrefix;
    private final boolean anchorToFloor;
    private final boolean autoFitToBlock;

    public ObjModelBlock(Properties properties, ResourceLocation modelId, float modelScale, String anchorPartPrefix, boolean anchorToFloor, boolean autoFitToBlock) {
        super(properties);
        this.modelId = modelId;
        this.modelScale = modelScale;
        this.anchorPartPrefix = anchorPartPrefix;
        this.anchorToFloor = anchorToFloor;
        this.autoFitToBlock = autoFitToBlock;
    }

    public ResourceLocation getModelId() {
        return modelId;
    }

    public float getModelScale() {
        return modelScale;
    }

    public String getAnchorPartPrefix() {
        return anchorPartPrefix;
    }

    public boolean isAnchorToFloor() {
        return anchorToFloor;
    }

    public boolean isAutoFitToBlock() {
        return autoFitToBlock;
    }

    public ObjBlockBehavior createBehavior() {
        return new NoBehavior();
    }

    @Override
    public RenderShape getRenderShape(BlockState state) {
        return RenderShape.ENTITYBLOCK_ANIMATED;
    }

    @Override
    public VoxelShape getShape(BlockState state, BlockGetter level, BlockPos blockPos, CollisionContext context) {
        return Shapes.block();
    }

    @Override
    public VoxelShape getCollisionShape(BlockState state, BlockGetter level, BlockPos blockPos, CollisionContext context) {
        return Shapes.empty();
    }

    @Override
    public boolean propagatesSkylightDown(BlockState state, BlockGetter reader, BlockPos blockPos) {
        return true;
    }

    @Override
    public int getLightBlock(BlockState state, BlockGetter level, BlockPos blockPos) {
        return 0;
    }

    @Override
    public float getShadeBrightness(BlockState state, BlockGetter level, BlockPos blockPos) {
        return 1.0f;
    }

    @Override
    public @Nullable ObjModelBlockEntity newBlockEntity(BlockPos blockPos, BlockState state) {
        return new ObjModelBlockEntity(blockPos, state);
    }

    @Override
    public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level level, BlockState state, BlockEntityType<T> blockEntityType) {
        if (blockEntityType != JRMBlockEntities.objModel) {
            return null;
        }

        return (tickerLevel, tickerPos, tickerState, blockEntity) -> ((ObjModelBlockEntity) blockEntity).tick();
    }

    @Override
    public void setPlacedBy(Level level, BlockPos blockPos, BlockState state, LivingEntity placer, ItemStack stack) {
        super.setPlacedBy(level, blockPos, state, placer, stack);

        if (level.getBlockEntity(blockPos) instanceof ObjModelBlockEntity blockEntity) {
            blockEntity.setPlacementYaw(placer.getYRot());
            blockEntity.onPlaced(placer, stack);
        }
    }

    @Override
    public void onRemove(BlockState state, Level level, BlockPos blockPos, BlockState newState, boolean isMoving) {
        if (state.getBlock() != newState.getBlock() && level.getBlockEntity(blockPos) instanceof ObjModelBlockEntity blockEntity) {
            blockEntity.onRemoved();
        }

        super.onRemove(state, level, blockPos, newState, isMoving);
    }

    @Override
    public boolean skipRendering(BlockState state, BlockState adjacentBlockState, Direction side) {
        return false;
    }
}
