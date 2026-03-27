package com.dooji.jrm.obj;

import com.dooji.jrm.client.obj.ObjModel;
import com.dooji.jrm.client.obj.ObjTransform;
import com.dooji.jrm.obj.behavior.CrossingBehavior;
import com.dooji.jrm.obj.behavior.NoBehavior;
import com.dooji.jrm.obj.behavior.ObjBlockBehavior;
import com.dooji.jrm.obj.behavior.SignalBehavior;
import com.dooji.jrm.rail.RailAnchor;
import com.dooji.jrm.rail.menu.StationSignOverlayMenu;
import com.dooji.jrm.registry.JRMBlockEntities;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.MenuProvider;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.entity.BlockEntity;
import org.jetbrains.annotations.Nullable;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Collections;

public class ObjModelBlockEntity extends BlockEntity implements MenuProvider {
    private static final String stationSignId = "sign_1";
    private static final int maxOverlayIdLength = 256;

    private final ResourceLocation modelId;
    private final ObjBlockBehavior behavior;

    private float placementYaw;
    private final Map<String, Integer> ledColors = new LinkedHashMap<>();
    private final Map<String, Boolean> ledStates = new LinkedHashMap<>();
    private final Map<String, Integer> ledColorsView = Collections.unmodifiableMap(ledColors);
    private final Map<String, Boolean> ledStatesView = Collections.unmodifiableMap(ledStates);
    private boolean tintOffWhenOff = true;
    private int offTintColor = 0x111111;
    private @Nullable RailAnchor railAnchor;
    private String stationSignOverlayId = "";

    public ObjModelBlockEntity(BlockPos blockPos, BlockState state) {
        super(JRMBlockEntities.objModel, blockPos, state);

        if (state.getBlock() instanceof ObjModelBlock modelBlock) {
            modelId = modelBlock.getModelId();
            behavior = modelBlock.createBehavior();
            behavior.initialize(this, modelBlock);
            return;
        }

        modelId = null;
        behavior = new NoBehavior();
    }

    public ResourceLocation getModelId() {
        return modelId;
    }

    public float getPlacementYaw() {
        return placementYaw;
    }

    public void setPlacementYaw(float yaw) {
        placementYaw = snapYaw(yaw);
        behavior.onPlacementYawChanged(this);
        syncToClient();
    }

    public void tick() {
        if (level == null) {
            return;
        }

        if (level.isClientSide) {
            behavior.tickClient(this);
            return;
        }

        behavior.tickServer(this);
    }

    public void tickSignalServer() {
        if (!(behavior instanceof SignalBehavior)) {
            return;
        }

        if (level == null || level.isClientSide) {
            return;
        }

        behavior.tickServer(this);
    }

    public void tickCrossing() {
        if (!(behavior instanceof CrossingBehavior)) {
            return;
        }

        if (level == null) {
            return;
        }

        if (level.isClientSide) {
            behavior.tickClient(this);
            return;
        }

        behavior.tickServer(this);
    }

    public void onPlaced(LivingEntity placer, ItemStack stack) {
        behavior.onPlaced(this, placer, stack);
    }

    public void onRemoved() {
        behavior.onRemoved(this);
    }

    public boolean hasLeds() {
        return !ledStates.isEmpty();
    }

    public Map<String, Integer> getLedColors() {
        return ledColorsView;
    }

    public Map<String, Boolean> getLedStates() {
        return ledStatesView;
    }

    public void configureLeds(String[] ledPartNames, int[] ledColorsByPart, boolean shouldTintOffWhenOff, int offTintColorValue) {
        ledColors.clear();
        ledStates.clear();
        tintOffWhenOff = shouldTintOffWhenOff;
        offTintColor = offTintColorValue & 0xFFFFFF;

        for (int ledIndex = 0; ledIndex < ledPartNames.length; ledIndex++) {
            String ledPartName = ledPartNames[ledIndex];
            ledStates.put(ledPartName, false);
            int ledColor = ledColorsByPart.length > ledIndex ? ledColorsByPart[ledIndex] : 0xFFFFFF;
            ledColors.put(ledPartName, ledColor);
        }
    }

    public boolean tintOffWhenOff() {
        return tintOffWhenOff;
    }

    public int offTintColor() {
        return offTintColor;
    }

    public @Nullable RailAnchor getRailAnchor() {
        return railAnchor;
    }

    public void setRailAnchor(@Nullable RailAnchor railAnchor) {
        this.railAnchor = railAnchor;
        behavior.onRailAnchorChanged(this, railAnchor);
        syncToClient();
    }

    public boolean isCrossingActive() {
        return behavior.isCrossingActive();
    }

    public float barrierAngleDeg(float partialTicks) {
        return behavior.getBarrierAngleDegrees(partialTicks);
    }

    public Map<String, ObjTransform> buildPartTransforms(ObjModel model, float partialTick) {
        return behavior.buildPartTransforms(model, this, partialTick);
    }

    public void setLedColor(String ledPartName, int rgb) {
        if (!ledColors.containsKey(ledPartName)) {
            return;
        }

        ledColors.put(ledPartName, rgb & 0xFFFFFF);
        syncToClient();
    }

    public void setLedState(String ledPartName, boolean isOn) {
        if (!ledStates.containsKey(ledPartName)) {
            return;
        }

        Boolean previousState = ledStates.put(ledPartName, isOn);
        if (previousState != null && previousState == isOn) {
            return;
        }

        syncToClient();
    }

    public boolean setLedStateInternal(String ledPartName, boolean isOn) {
        if (!ledStates.containsKey(ledPartName)) {
            return false;
        }

        Boolean previousState = ledStates.put(ledPartName, isOn);
        return previousState == null || previousState != isOn;
    }

    public void setState(boolean isOn) {
        boolean changed = false;
        for (String ledPartName : ledStates.keySet()) {
            Boolean previousState = ledStates.put(ledPartName, isOn);
            changed |= previousState == null || previousState != isOn;
        }

        if (changed) {
            syncToClient();
        }
    }

    public void markDirty() {
        setChanged();
    }

    public void syncToClient() {
        sync();
    }

    public boolean isStationSign() {
        return modelId != null && stationSignId.equals(modelId.getPath());
    }

    public String getStationSignOverlayId() {
        return stationSignOverlayId;
    }

    public void setStationSignOverlayId(String overlayId) {
        if (!isStationSign()) {
            return;
        }

        stationSignOverlayId = sanitizeOverlayId(overlayId);
        sync();
    }

    @Override
    public void setLevel(Level level) {
        super.setLevel(level);

        if (level != null) {
            behavior.onLevelSet(this, level);
        }
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);

        placementYaw = snapYaw(tag.getFloat("PlacementYaw"));
        railAnchor = tag.contains("RailAnchor") ? RailAnchor.load(tag.getCompound("RailAnchor")) : null;

        if (tag.contains("LedColors")) {
            CompoundTag ledColorsTag = tag.getCompound("LedColors");
            for (String ledPartName : ledColorsTag.getAllKeys()) {
                ledColors.put(ledPartName, ledColorsTag.getInt(ledPartName));
            }
        }

        if (tag.contains("LedStates")) {
            CompoundTag ledStatesTag = tag.getCompound("LedStates");
            for (String ledPartName : ledStatesTag.getAllKeys()) {
                ledStates.put(ledPartName, ledStatesTag.getBoolean(ledPartName));
            }
        }

        stationSignOverlayId = sanitizeOverlayId(tag.getString("StationSignOverlayId"));

        behavior.load(this, tag);
        behavior.onRailAnchorChanged(this, railAnchor);
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        tag.putFloat("PlacementYaw", placementYaw);

        if (railAnchor != null) {
            CompoundTag railAnchorTag = new CompoundTag();
            railAnchor.save(railAnchorTag);
            tag.put("RailAnchor", railAnchorTag);
        }

        if (!ledColors.isEmpty()) {
            CompoundTag ledColorsTag = new CompoundTag();
            for (Map.Entry<String, Integer> entry : ledColors.entrySet()) {
                ledColorsTag.putInt(entry.getKey(), entry.getValue());
            }

            tag.put("LedColors", ledColorsTag);
        }

        if (!ledStates.isEmpty()) {
            CompoundTag ledStatesTag = new CompoundTag();
            for (Map.Entry<String, Boolean> entry : ledStates.entrySet()) {
                ledStatesTag.putBoolean(entry.getKey(), entry.getValue());
            }

            tag.put("LedStates", ledStatesTag);
        }

        if (isStationSign() && !stationSignOverlayId.isEmpty()) {
            tag.putString("StationSignOverlayId", stationSignOverlayId);
        }

        behavior.save(this, tag);
    }

    @Override
    public CompoundTag getUpdateTag(HolderLookup.Provider registries) {
        return saveCustomOnly(registries);
    }

    @Override
    public @Nullable Packet<ClientGamePacketListener> getUpdatePacket() {
        return ClientboundBlockEntityDataPacket.create(this);
    }

    @Override
    public Component getDisplayName() {
        return Component.translatable("screen.jrm.station_sign_overlay.title");
    }

    @Override
    public @Nullable AbstractContainerMenu createMenu(int containerId, Inventory playerInventory, Player player) {
        return isStationSign() ? new StationSignOverlayMenu(containerId, playerInventory, worldPosition) : null;
    }

    private void sync() {
        setChanged();

        if (level != null) {
            level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), 3);
        }
    }

    private static float snapYaw(float yawDegrees) {
        float yaw = (yawDegrees % 360.0f + 360.0f) % 360.0f;
        float nearestMultipleOf90 = Math.round(yaw / 90.0f) * 90.0f;
        float differenceToNearestMultiple = Math.abs(yaw - nearestMultipleOf90);

        if (differenceToNearestMultiple <= 5.0f || differenceToNearestMultiple >= 355.0f) {
            return nearestMultipleOf90;
        }

        return yaw;
    }

    private static String sanitizeOverlayId(String value) {
        if (value == null) {
            return "";
        }

        String sanitized = value.trim();
        return sanitized.length() > maxOverlayIdLength ? sanitized.substring(0, maxOverlayIdLength) : sanitized;
    }
}
