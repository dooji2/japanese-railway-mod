package com.dooji.jrm.obj;

import com.dooji.jrm.obj.behavior.CrossingBehavior;
import com.dooji.jrm.obj.behavior.ObjBlockBehavior;
import com.dooji.jrm.rail.RailCrossingRegistry;
import com.dooji.jrm.scenario.ScenarioLinkMarkerRegistry;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;

public class ObjCrossingBlock extends ObjModelBlock {
    private final String[] ledPartNames;
    private final int[] ledColors;
    private final boolean tintOffWhenOff;
    private final int offTintColor;

    public enum BarrierAxis {
        X,
        Y,
        Z
    }

    private final BarrierAxis barrierAxis;
    private final boolean barrierInvert;
    private final float barrierAngleOffsetDeg;

    public ObjCrossingBlock(
            Properties properties, ResourceLocation modelId, float modelScale, String anchorPartPrefix,
            boolean anchorToFloor, boolean autoFitToBlock, String[] ledPartNames, int[] ledColors,
            boolean tintOffWhenOff, int offTintColor
    ) {
        this(
                properties, modelId, modelScale, anchorPartPrefix,
                anchorToFloor, autoFitToBlock, ledPartNames, ledColors,
                tintOffWhenOff, offTintColor, BarrierAxis.X, true, 0.0f
        );
    }

    public ObjCrossingBlock(
            Properties properties, ResourceLocation modelId, float modelScale, String anchorPartPrefix,
            boolean anchorToFloor, boolean autoFitToBlock, String[] ledPartNames, int[] ledColors,
            boolean tintOffWhenOff, int offTintColor, BarrierAxis barrierAxis, boolean barrierInvert,
            float barrierAngleOffsetDeg
    ) {
        super(properties, modelId, modelScale, anchorPartPrefix, anchorToFloor, autoFitToBlock);

        this.ledPartNames = ledPartNames;
        this.ledColors = ledColors;
        this.tintOffWhenOff = tintOffWhenOff;
        this.offTintColor = offTintColor & 0xFFFFFF;

        this.barrierAxis = barrierAxis;
        this.barrierInvert = barrierInvert;
        this.barrierAngleOffsetDeg = barrierAngleOffsetDeg;
    }

    public String[] getLedPartNames() {
        return ledPartNames;
    }

    public int[] getLedColors() {
        return ledColors;
    }

    public boolean tintOffWhenOff() {
        return tintOffWhenOff;
    }

    public int offTintColor() {
        return offTintColor;
    }

    public BarrierAxis barrierAxis() {
        return barrierAxis;
    }

    public boolean barrierInvert() {
        return barrierInvert;
    }

    public float barrierAngleOffsetDeg() {
        return barrierAngleOffsetDeg;
    }

    @Override
    public boolean supportsLinkMarkers() {
        return true;
    }

    @Override
    public boolean allowsMultipleLinkMarkers() {
        return true;
    }

    @Override
    public ObjBlockBehavior createBehavior() {
        return new CrossingBehavior(this);
    }

    @Override
    public void onRemove(BlockState state, Level level, BlockPos blockPos, BlockState newState, boolean isMoving) {
        if (!level.isClientSide && state.getBlock() != newState.getBlock()) {
            RailCrossingRegistry.get(level).removeCrossing(blockPos);
            ScenarioLinkMarkerRegistry.get(level).removeByLinkedBlockPos(blockPos);
        }

        super.onRemove(state, level, blockPos, newState, isMoving);
    }

    @Override
    public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level level, BlockState state, BlockEntityType<T> blockEntityType) {
        if (blockEntityType != blockEntityType()) {
            return null;
        }

        return (tickerLevel, tickerPos, tickerState, blockEntity) -> ((ObjModelBlockEntity) blockEntity).tickCrossing();
    }
}
