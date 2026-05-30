package com.dooji.jrm.obj;

import com.dooji.jrm.obj.behavior.ObjBlockBehavior;
import com.dooji.jrm.registry.JRMBlockEntities;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.AttachFace;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.DirectionProperty;
import net.minecraft.world.level.block.state.properties.EnumProperty;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.jetbrains.annotations.Nullable;

import java.util.function.Supplier;

public class ObjModelBlock extends Block implements EntityBlock {
    private static final DirectionProperty facing = BlockStateProperties.HORIZONTAL_FACING;
    private static final EnumProperty<AttachFace> attachFace = BlockStateProperties.ATTACH_FACE;

    public enum PlacementMode {
        PLAYER_YAW,
        SNAP_ATTACHMENT
    }

    private final ResourceLocation modelId;
    private final float modelScale;
    private final String anchorPartPrefix;
    private final boolean anchorToFloor;
    private final boolean autoFitToBlock;
    private final PlacementMode placementMode;
    private final Supplier<? extends BlockEntityType<? extends ObjModelBlockEntity>> blockEntityTypeSupplier;

    public ObjModelBlock(Properties properties, ResourceLocation modelId, float modelScale, String anchorPartPrefix, boolean anchorToFloor, boolean autoFitToBlock) {
        this(properties, modelId, modelScale, anchorPartPrefix, anchorToFloor, autoFitToBlock, PlacementMode.PLAYER_YAW);
    }

    public ObjModelBlock(Properties properties, ResourceLocation modelId, float modelScale, String anchorPartPrefix, boolean anchorToFloor, boolean autoFitToBlock, PlacementMode placementMode) {
        this(properties, modelId, modelScale, anchorPartPrefix, anchorToFloor, autoFitToBlock, placementMode, () -> JRMBlockEntities.objModel);
    }

    public ObjModelBlock(Properties properties, ResourceLocation modelId, float modelScale, String anchorPartPrefix, boolean anchorToFloor, boolean autoFitToBlock, Supplier<? extends BlockEntityType<? extends ObjModelBlockEntity>> blockEntityTypeSupplier) {
        this(properties, modelId, modelScale, anchorPartPrefix, anchorToFloor, autoFitToBlock, PlacementMode.PLAYER_YAW, blockEntityTypeSupplier);
    }

    public ObjModelBlock(
            Properties properties, ResourceLocation modelId, float modelScale, String anchorPartPrefix,
            boolean anchorToFloor, boolean autoFitToBlock, PlacementMode placementMode,
            Supplier<? extends BlockEntityType<? extends ObjModelBlockEntity>> blockEntityTypeSupplier
    ) {
        super(properties);
        this.modelId = modelId;
        this.modelScale = modelScale;
        this.anchorPartPrefix = anchorPartPrefix;
        this.anchorToFloor = anchorToFloor;
        this.autoFitToBlock = autoFitToBlock;
        this.placementMode = placementMode;
        this.blockEntityTypeSupplier = blockEntityTypeSupplier;
        registerDefaultState(defaultBlockState().setValue(facing, Direction.NORTH).setValue(attachFace, AttachFace.FLOOR));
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

    public PlacementMode placementMode() {
        return placementMode;
    }

    public BlockEntityType<? extends ObjModelBlockEntity> blockEntityType() {
        return blockEntityTypeSupplier.get();
    }

    public boolean supportsLinkMarkers() {
        return false;
    }

    public boolean allowsMultipleLinkMarkers() {
        return false;
    }

    public ObjBlockBehavior createBehavior() {
        return ObjBlockBehavior.EMPTY;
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
        return new ObjModelBlockEntity(blockEntityType(), blockPos, state);
    }

    @Override
    public @Nullable BlockState getStateForPlacement(BlockPlaceContext context) {
        BlockState placementState = defaultBlockState();
        if (placementMode != PlacementMode.SNAP_ATTACHMENT) {
            return placementState;
        }

        Direction clickedFace = context.getClickedFace();
        AttachFace resolvedAttachFace = switch (clickedFace) {
            case DOWN -> AttachFace.CEILING;
            case UP -> AttachFace.FLOOR;
            default -> AttachFace.WALL;
        };
        
        Direction resolvedFacing = clickedFace.getAxis().isHorizontal() ? clickedFace.getOpposite() : context.getHorizontalDirection();
        return placementState.setValue(facing, resolvedFacing).setValue(attachFace, resolvedAttachFace);
    }

    @Override
    public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level level, BlockState state, BlockEntityType<T> blockEntityType) {
        if (blockEntityType != blockEntityType()) {
            return null;
        }

        return (tickerLevel, tickerPos, tickerState, blockEntity) -> ((ObjModelBlockEntity) blockEntity).tick();
    }

    @Override
    public void setPlacedBy(Level level, BlockPos blockPos, BlockState state, LivingEntity placer, ItemStack stack) {
        super.setPlacedBy(level, blockPos, state, placer, stack);

        if (level.getBlockEntity(blockPos) instanceof ObjModelBlockEntity blockEntity) {
            if (placementMode != PlacementMode.SNAP_ATTACHMENT) {
                blockEntity.setPlacementYaw(placer.getYRot());
            } else {
                BlockState placedState = level.getBlockState(blockPos);
                AttachFace resolvedAttachFace = placedState.getValue(attachFace);
                Direction resolvedFacing = placedState.getValue(facing);
                blockEntity.setPlacement(switch (resolvedAttachFace) {
                    case FLOOR -> ObjModelBlockEntity.AttachFace.FLOOR;
                    case CEILING -> ObjModelBlockEntity.AttachFace.CEILING;
                    case WALL -> ObjModelBlockEntity.AttachFace.WALL;
                }, resolvedFacing.toYRot());
            }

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

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(facing, attachFace);
    }
}
