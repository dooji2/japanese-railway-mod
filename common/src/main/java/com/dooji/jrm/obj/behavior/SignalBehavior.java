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
    private static final List<SignalAspect> headAspects = List.of(SignalAspect.GREEN, SignalAspect.YELLOW, SignalAspect.RED);

    private final String[] ledPartNames;
    private final int[] ledColors;
    private final boolean tintOffWhenOff;
    private final int offTintColor;

    private boolean pendingSignalRegister = true;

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
        boolean changed = applyHeadAspect(blockEntity, 0, nextAspect);

        if (changed) {
            ScenarioMapPushManager.markDirty(level);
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

    @Override
    public RailSignalRegistry.SignalRouteAspects signalAspects(ObjModelBlockEntity blockEntity) {
        return new RailSignalRegistry.SignalRouteAspects(headAspect(blockEntity, 0), null);
    }

    final void ensureSignalRegistered(ObjModelBlockEntity blockEntity) {
        if (!pendingSignalRegister) {
            return;
        }

        onLinkMarkersChanged(blockEntity, blockEntity.linkMarkers());
    }

    final SignalAspect headAspect(ObjModelBlockEntity blockEntity, int offset) {
        for (int index = 0; index < headAspects.size() && offset + index < ledPartNames.length; index++) {
            if (Boolean.TRUE.equals(blockEntity.getLedStates().get(ledPartNames[offset + index]))) {
                return headAspects.get(index);
            }
        }

        return null;
    }

    final boolean applyHeadAspect(ObjModelBlockEntity blockEntity, int offset, SignalAspect aspect) {
        boolean changed = false;
        for (int index = 0; index < headAspects.size() && offset + index < ledPartNames.length; index++) {
            changed |= blockEntity.setLedStateInternal(ledPartNames[offset + index], aspect == headAspects.get(index));
        }

        return changed;
    }
}
