package com.dooji.jrm.obj.behavior;

import com.dooji.jrm.network.ScenarioMapPushManager;
import com.dooji.jrm.network.ScriptSync;
import com.dooji.jrm.obj.ObjModelBlock;
import com.dooji.jrm.obj.ObjModelBlockEntity;
import com.dooji.jrm.obj.ObjSignalBlock;
import com.dooji.jrm.scenario.ScenarioLinkMarkerRegistry.LinkMarker;
import com.dooji.jrm.signal.RailSignalRegistry;
import com.dooji.jrm.signal.SignalAspect;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.level.Level;
import net.minecraft.server.level.ServerLevel;

import java.util.List;
import java.util.Objects;

public class SignalBehavior implements ObjBlockBehavior {
    private final String[] ledPartNames;
    private final int[] ledColors;
    private final boolean tintOffWhenOff;
    private final int offTintColor;

    private boolean pendingSignalRegister = true;
    private SignalAspect signalAspect;

    public SignalBehavior(ObjSignalBlock signalBlock) {
        ledPartNames = signalBlock.getLedPartNames();
        ledColors = signalBlock.getLedColors();
        tintOffWhenOff = signalBlock.tintOffWhenOff();
        offTintColor = signalBlock.offTintColor();
    }

    @Override
    public void initialize(ObjModelBlockEntity blockEntity, ObjModelBlock block) {
        blockEntity.configureLeds(ledPartNames, ledColors, tintOffWhenOff, offTintColor);
    }

    @Override
    public void onPlacementYawChanged(ObjModelBlockEntity blockEntity) {
        pendingSignalRegister = true;
    }

    @Override
    public void onLinkMarkersChanged(ObjModelBlockEntity blockEntity, List<LinkMarker> linkMarkers) {
        pendingSignalRegister = false;

        Level level = blockEntity.getLevel();
        if (level == null || level.isClientSide) {
            return;
        }

        RailSignalRegistry railSignalRegistry = RailSignalRegistry.get(level);
        RailSignalRegistry.SignalMarkerState previousMarkerState = railSignalRegistry.markerState(blockEntity.getBlockPos());
        railSignalRegistry.updateSignal(level, blockEntity.getBlockPos(), blockEntity.getPlacementYaw());
        if (!Objects.equals(previousMarkerState, railSignalRegistry.markerState(blockEntity.getBlockPos()))) {
            ScriptSync.broadcastTrack((ServerLevel) level);
        }
    }

    @Override
    public void tickServer(ObjModelBlockEntity blockEntity) {
        Level level = blockEntity.getLevel();
        if (level == null || level.isClientSide) {
            return;
        }

        ensureSignalRegistered(blockEntity);

        RailSignalRegistry railSignalRegistry = RailSignalRegistry.get(level);
        SignalAspect nextAspect = railSignalRegistry.markerState(blockEntity.getBlockPos()) == null ? null : railSignalRegistry.getAspect(level, blockEntity.getBlockPos());
        if (nextAspect == signalAspect) {
            return;
        }

        signalAspect = nextAspect;
        ScenarioMapPushManager.markDirty(level);

        boolean changed = applyHeadAspect(blockEntity, 0, nextAspect);

        if (changed) {
            blockEntity.syncToClient();
        }
    }

    @Override
    public void load(ObjModelBlockEntity blockEntity, CompoundTag tag) {
        pendingSignalRegister = true;
    }

    @Override
    public void onRemoved(ObjModelBlockEntity blockEntity) {
        Level level = blockEntity.getLevel();
        if (level != null && !level.isClientSide) {
            RailSignalRegistry.get(level).removeSignal(blockEntity.getBlockPos());
        }
    }

    final void ensureSignalRegistered(ObjModelBlockEntity blockEntity) {
        if (!pendingSignalRegister) {
            return;
        }

        onLinkMarkersChanged(blockEntity, blockEntity.linkMarkers());
    }

    final boolean applyHeadAspect(ObjModelBlockEntity blockEntity, int offset, SignalAspect aspect) {
        boolean changed = false;

        if (ledPartNames.length > offset) {
            changed |= blockEntity.setLedStateInternal(ledPartNames[offset], aspect == SignalAspect.GREEN);
        }

        if (ledPartNames.length > offset + 1) {
            changed |= blockEntity.setLedStateInternal(ledPartNames[offset + 1], aspect == SignalAspect.YELLOW);
        }

        if (ledPartNames.length > offset + 2) {
            changed |= blockEntity.setLedStateInternal(ledPartNames[offset + 2], aspect == SignalAspect.RED);
        }

        return changed;
    }
}
