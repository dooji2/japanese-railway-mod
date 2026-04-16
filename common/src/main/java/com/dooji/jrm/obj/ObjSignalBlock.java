package com.dooji.jrm.obj;

import com.dooji.jrm.network.ScenarioMapPushManager;
import com.dooji.jrm.network.ScriptSync;
import com.dooji.jrm.obj.behavior.ObjBlockBehavior;
import com.dooji.jrm.obj.behavior.SignalBehavior;
import com.dooji.jrm.scenario.ScenarioLinkMarkerRegistry;
import com.dooji.jrm.signal.RailSignalRegistry;
import com.dooji.jrm.registry.JRMBlockEntities;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;

public class ObjSignalBlock extends ObjModelBlock {
    private final String[] ledPartNames;
    private final int[] ledColors;
    private final boolean tintOffWhenOff;
    private final int offTintColor;

    public ObjSignalBlock(
            Properties properties, ResourceLocation modelId, float modelScale, String anchorPartPrefix,
            boolean anchorToFloor, boolean autoFitToBlock, String[] ledPartNames, int[] ledColors,
            boolean tintOffWhenOff, int offTintColor
    ) {
        super(properties, modelId, modelScale, anchorPartPrefix, anchorToFloor, autoFitToBlock);
        this.ledPartNames = ledPartNames != null ? ledPartNames : new String[0];
        this.ledColors = ledColors != null ? ledColors : new int[0];
        this.tintOffWhenOff = tintOffWhenOff;
        this.offTintColor = offTintColor & 0xFFFFFF;
    }

    public ObjSignalBlock(
            Properties properties, ResourceLocation modelId, float modelScale, String anchorPartPrefix,
            boolean anchorToFloor, boolean autoFitToBlock, String[] ledPartNames, boolean tintOffWhenOff
    ) {
        this(
                properties, modelId, modelScale, anchorPartPrefix,
                anchorToFloor, autoFitToBlock, ledPartNames, new int[0],
                tintOffWhenOff, 0x111111
        );
    }

    public ObjSignalBlock(
            Properties properties, ResourceLocation modelId, float modelScale, String anchorPartPrefix,
            boolean anchorToFloor, boolean autoFitToBlock, String[] ledPartNames, boolean tintOffWhenOff,
            int offTintColor
    ) {
        this(
                properties, modelId, modelScale, anchorPartPrefix,
                anchorToFloor, autoFitToBlock, ledPartNames, new int[0],
                tintOffWhenOff, offTintColor
        );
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

    @Override
    public ObjBlockBehavior createBehavior() {
        return new SignalBehavior(this);
    }

    @Override
    public void onRemove(BlockState state, Level level, BlockPos blockPos, BlockState newState, boolean isMoving) {
        if (!level.isClientSide && state.getBlock() != newState.getBlock()) {
            RailSignalRegistry railSignalRegistry = RailSignalRegistry.get(level);
            boolean hadSignalMarker = railSignalRegistry.markerState(blockPos) != null;
            railSignalRegistry.removeSignal(blockPos);
            ScenarioLinkMarkerRegistry.get(level).removeByLinkedBlockPos(blockPos);
            ScenarioMapPushManager.markDirty(level);
            if (hadSignalMarker) {
                ScriptSync.broadcastTrack((ServerLevel) level);
            }
        }

        super.onRemove(state, level, blockPos, newState, isMoving);
    }

    @Override
    public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level level, BlockState state, BlockEntityType<T> blockEntityType) {
        if (level.isClientSide) {
            return null;
        }

        if (blockEntityType != JRMBlockEntities.objModel) {
            return null;
        }

        return (tickerLevel, tickerPos, tickerState, blockEntity) -> ((ObjModelBlockEntity) blockEntity).tickSignalServer();
    }
}
