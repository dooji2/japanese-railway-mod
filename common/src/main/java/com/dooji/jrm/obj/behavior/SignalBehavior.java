package com.dooji.jrm.obj.behavior;

import com.dooji.jrm.network.ScenarioMapPushManager;
import com.dooji.jrm.obj.ObjModelBlock;
import com.dooji.jrm.obj.ObjModelBlockEntity;
import com.dooji.jrm.obj.ObjSignalBlock;
import com.dooji.jrm.signal.RailSignalRegistry;
import com.dooji.jrm.signal.SignalAspect;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.level.Level;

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
    public void tickServer(ObjModelBlockEntity blockEntity) {
        Level level = blockEntity.getLevel();
        if (level == null || level.isClientSide) {
            return;
        }

        if (pendingSignalRegister) {
            pendingSignalRegister = false;
            RailSignalRegistry.get(level).updateSignal(level, blockEntity.getBlockPos(), blockEntity.getPlacementYaw());
        }

        SignalAspect nextAspect = RailSignalRegistry.get(level).getAspect(level, blockEntity.getBlockPos());
        if (nextAspect == signalAspect) {
            return;
        }

        signalAspect = nextAspect;
        ScenarioMapPushManager.markDirty(level);

        boolean changed = false;
        if (ledPartNames.length > 0) {
            changed |= blockEntity.setLedStateInternal(ledPartNames[0], nextAspect == SignalAspect.GREEN);
        }

        if (ledPartNames.length > 1) {
            changed |= blockEntity.setLedStateInternal(ledPartNames[1], nextAspect == SignalAspect.YELLOW);
        }

        if (ledPartNames.length > 2) {
            changed |= blockEntity.setLedStateInternal(ledPartNames[2], nextAspect == SignalAspect.RED);
        }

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
}
