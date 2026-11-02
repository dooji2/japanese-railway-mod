package com.dooji.jrm.rail.block;

import com.dooji.jrm.rail.menu.SpeedLimitSignMenu;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.MenuProvider;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import org.jetbrains.annotations.Nullable;

import java.util.Objects;

public abstract class AbstractSpeedLimitSignBlockEntity extends BlockEntity implements MenuProvider {
    protected static final double signMaxDistance = 2.5;
    private static final int maxOverlayIdLength = 256;

    private int speedLimit = 0;
    private float placementYaw = 0.0f;
    private boolean pendingRegister = true;
    private String overlayId = "";
    private ResourceLocation tracksideModelId;

    protected AbstractSpeedLimitSignBlockEntity(BlockEntityType<?> type, BlockPos blockPos, BlockState state) {
        super(type, blockPos, state);
    }

    public int getSpeedLimit() {
        return speedLimit;
    }

    public float getPlacementYaw() {
        return placementYaw;
    }

    public @Nullable ResourceLocation tracksideModelId() {
        return tracksideModelId;
    }

    public void setTracksideModelId(ResourceLocation modelId) {
        ResourceLocation selectedModelId = modelId.equals(BuiltInRegistries.BLOCK.getKey(getBlockState().getBlock())) ? null : modelId;
        if (!Objects.equals(tracksideModelId, selectedModelId)) {
            tracksideModelId = selectedModelId;
            sync();
        }
    }

    public String getOverlayId() {
        return overlayId;
    }

    public void setPlacementYaw(float placementYawDegrees) {
        this.placementYaw = snapYaw(placementYawDegrees);
        sync();
    }

    public void setSpeedLimit(int speedLimitValue) {
        this.speedLimit = Math.max(0, speedLimitValue);
        sync();

        if (level != null && !level.isClientSide) {
            pendingRegister = true;
        }
    }

    public void setOverlayId(String overlayId) {
        this.overlayId = sanitizeOverlayId(overlayId);
        sync();
    }

    public abstract void updateRailNetwork();

    public void tickServer() {
        if (!pendingRegister || level == null || level.isClientSide) {
            return;
        }

        if (!level.isLoaded(worldPosition)) {
            return;
        }

        pendingRegister = false;
        updateRailNetwork();
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        speedLimit = tag.getInt("SpeedLimit");
        placementYaw = snapYaw(tag.getFloat("PlacementYaw"));
        overlayId = sanitizeOverlayId(tag.getString("OverlayId"));
        tracksideModelId = tag.contains("TracksideModelId", Tag.TAG_STRING) ? ResourceLocation.tryParse(tag.getString("TracksideModelId")) : null;
        pendingRegister = true;
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        tag.putInt("SpeedLimit", speedLimit);
        tag.putFloat("PlacementYaw", placementYaw);
        if (!overlayId.isEmpty()) {
            tag.putString("OverlayId", overlayId);
        }

        if (tracksideModelId != null) {
            tag.putString("TracksideModelId", tracksideModelId.toString());
        }
    }

    @Override
    public CompoundTag getUpdateTag(HolderLookup.Provider registries) {
        return saveCustomOnly(registries);
    }

    @Override
    public @Nullable Packet<ClientGamePacketListener> getUpdatePacket() {
        return ClientboundBlockEntityDataPacket.create(this);
    }

    private void sync() {
        setChanged();
        if (level != null) {
            level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), 3);
        }
    }

    @Override
    public Component getDisplayName() {
        return Component.translatable("block.jrm.speed_limit_sign_directional");
    }

    @Override
    public @Nullable AbstractContainerMenu createMenu(int containerId, Inventory playerInventory, Player player) {
        return new SpeedLimitSignMenu(containerId, playerInventory, worldPosition);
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
