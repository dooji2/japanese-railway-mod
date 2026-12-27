package com.dooji.jrm.obj;

import com.dooji.jrm.client.obj.ObjModel;
import com.dooji.jrm.client.obj.ObjTransform;
import com.dooji.jrm.obj.behavior.ObjBlockBehavior;
import com.dooji.jrm.rail.RailAnchor;
import com.dooji.jrm.rail.menu.RailwayPidsMenu;
import com.dooji.jrm.rail.menu.RailwaySignOverlayMenu;
import com.dooji.jrm.rail.menu.StationSignOverlayMenu;
import com.dooji.jrm.registry.JRMBlockEntities;
import com.dooji.jrm.scenario.ScenarioLinkMarkerRegistry;
import com.dooji.jrm.scenario.ScenarioLinkMarkerRegistry.LinkMarker;
import com.dooji.jrm.scenario.ScenarioTrainDriverRegistry;
import com.dooji.jrm.signal.RailSignalRegistry.SignalRouteAspects;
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
import net.minecraft.util.StringUtil;
import net.minecraft.world.MenuProvider;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityType;
import org.jetbrains.annotations.Nullable;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Collections;
import java.util.List;
import java.util.ArrayList;
import java.util.Objects;

public class ObjModelBlockEntity extends BlockEntity implements MenuProvider {
    public enum AttachFace {
        FLOOR,
        CEILING,
        WALL
    }

    public static final int maxRailwayPidsDirectionHeadingLength = 64;
    private static final int maxOverlayIdLength = 256;

    private final ResourceLocation modelId;
    private final ObjBlockBehavior behavior;

    private float placementYaw;
    private AttachFace attachFace = AttachFace.FLOOR;
    private final Map<String, Integer> ledColors = new LinkedHashMap<>();
    private final Map<String, Boolean> ledStates = new LinkedHashMap<>();
    private final Map<String, Integer> ledColorsView = Collections.unmodifiableMap(ledColors);
    private final Map<String, Boolean> ledStatesView = Collections.unmodifiableMap(ledStates);
    private boolean tintOffWhenOff = true;
    private int offTintColor = 0x111111;
    private @Nullable RailAnchor railAnchor;
    private ResourceLocation tracksideModelId;
    private String stationSignOverlayId = "";
    private String railwaySignOverlayId = "";
    private String railwayPidsOverlayId = "";
    private ResourceLocation railwayPidsModelId;
    private RailwayPidsRowDisplay railwayPidsFirstRow = RailwayPidsRowDisplay.empty();
    private RailwayPidsRowDisplay railwayPidsSecondRow = RailwayPidsRowDisplay.empty();
    private final List<Integer> railwayPidsWatchedPlatformIds = new ArrayList<>();
    private String railwayPidsDirectionHeading = "";
    private String railwayPidsPlatformNumber = "";

    public ObjModelBlockEntity(BlockPos blockPos, BlockState state) {
        this(resolveBlockEntityType(state), blockPos, state);
    }

    public ObjModelBlockEntity(BlockEntityType<? extends ObjModelBlockEntity> blockEntityType, BlockPos blockPos, BlockState state) {
        super(blockEntityType, blockPos, state);

        ObjModelBlock modelBlock = (ObjModelBlock) state.getBlock();
        modelId = modelBlock.getModelId();
        behavior = modelBlock.createBehavior();
        behavior.initialize(this, modelBlock);
    }

    public ResourceLocation getModelId() {
        return modelId;
    }

    public float getPlacementYaw() {
        return placementYaw;
    }

    public AttachFace getAttachFace() {
        return attachFace;
    }

    public void setPlacementYaw(float yaw) {
        placementYaw = snapYaw(yaw);
        attachFace = AttachFace.FLOOR;
        behavior.onPlacementYawChanged(this);
        syncToClient();
    }

    public void setPlacement(BlockState state) {
        placementYaw = snapYaw(state.getValue(BlockStateProperties.HORIZONTAL_FACING).toYRot());
        attachFace = switch (state.getValue(BlockStateProperties.ATTACH_FACE)) {
            case FLOOR -> AttachFace.FLOOR;
            case CEILING -> AttachFace.CEILING;
            case WALL -> AttachFace.WALL;
        };
        behavior.onPlacementYawChanged(this);
        syncToClient();
    }

    public void tick() {
        if (level.isClientSide) {
            behavior.tickClient(this);
            return;
        }

        behavior.tickServer(this);
    }

    public void tickSignalServer() {
        behavior.tickServer(this);
    }

    public void tickCrossing() {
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

    public boolean supportsLinkMarkers() {
        return getBlockState().getBlock() instanceof ObjModelBlock modelBlock && modelBlock.supportsLinkMarkers();
    }

    public boolean allowsMultipleLinkMarkers() {
        return getBlockState().getBlock() instanceof ObjModelBlock modelBlock && modelBlock.allowsMultipleLinkMarkers();
    }

    public List<LinkMarker> linkMarkers() {
        if (level == null) {
            return List.of();
        }

        return ScenarioLinkMarkerRegistry.get(level).findAllByLinkedBlockPos(worldPosition);
    }

    public void onLinkMarkersChanged(List<LinkMarker> linkMarkers) {
        behavior.onLinkMarkersChanged(this, linkMarkers);
    }

    public @Nullable SignalRouteAspects signalAspects() {
        return behavior.signalAspects(this);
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
        return getBlockState().getBlock() instanceof SignStandBlock;
    }

    public boolean isRailwaySign() {
        return getBlockState().getBlock() instanceof RailwaySignBlock;
    }

    public boolean isRailwayPids() {
        return getBlockState().getBlock() instanceof RailwayPidsBlock;
    }

    public String getStationSignOverlayId() {
        return stationSignOverlayId;
    }

    public void setStationSignOverlayId(String overlayId) {
        stationSignOverlayId = sanitizeOverlayId(overlayId);
        sync();
    }

    public String getRailwaySignOverlayId() {
        return railwaySignOverlayId;
    }

    public void setRailwaySignOverlayId(String overlayId) {
        railwaySignOverlayId = sanitizeOverlayId(overlayId);
        sync();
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

    public ResourceLocation railwayPidsModelId() {
        return railwayPidsModelId == null ? modelId : railwayPidsModelId;
    }

    public void setRailwayPidsModelId(ResourceLocation modelId) {
        if (!modelId.equals(railwayPidsModelId())) {
            railwayPidsModelId = modelId.equals(this.modelId) ? null : modelId;
            sync();
        }
    }

    public String getRailwayPidsOverlayId() {
        return railwayPidsOverlayId;
    }

    public void setRailwayPidsOverlayId(String overlayId) {
        railwayPidsOverlayId = sanitizeOverlayId(overlayId);
        sync();
    }

    public RailwayPidsRowDisplay railwayPidsFirstRow() {
        return railwayPidsFirstRow;
    }

    public RailwayPidsRowDisplay railwayPidsSecondRow() {
        return railwayPidsSecondRow;
    }

    public String railwayPidsPlatformNumber() {
        return railwayPidsPlatformNumber;
    }

    public void setRailwayPidsDisplay(RailwayPidsRowDisplay firstRow, RailwayPidsRowDisplay secondRow, String platformNumber) {
        RailwayPidsRowDisplay normalizedFirstRow = firstRow != null ? firstRow : RailwayPidsRowDisplay.empty();
        RailwayPidsRowDisplay normalizedSecondRow = secondRow != null ? secondRow : RailwayPidsRowDisplay.empty();
        if (railwayPidsFirstRow.equals(normalizedFirstRow) && railwayPidsSecondRow.equals(normalizedSecondRow) && railwayPidsPlatformNumber.equals(platformNumber)) {
            return;
        }

        railwayPidsFirstRow = normalizedFirstRow;
        railwayPidsSecondRow = normalizedSecondRow;
        railwayPidsPlatformNumber = platformNumber;
        sync();
    }

    public int railwayPidsWatchedPlatformCount() {
        return railwayPidsWatchedPlatformIds.size();
    }

    public List<Integer> railwayPidsWatchedPlatformIds() {
        return List.copyOf(railwayPidsWatchedPlatformIds);
    }

    public String railwayPidsDirectionHeading() {
        return railwayPidsDirectionHeading;
    }

    public void setRailwayPidsConfig(List<Integer> watchedPlatformIds, String directionHeading) {
        List<Integer> normalizedWatchedPlatformIds = normalizeRailwayPidsWatchedPlatformIds(watchedPlatformIds);
        String normalizedDirectionHeading = normalizeRailwayPidsDirectionHeading(directionHeading);
        if (railwayPidsWatchedPlatformIds.equals(normalizedWatchedPlatformIds) && railwayPidsDirectionHeading.equals(normalizedDirectionHeading)) {
            return;
        }

        railwayPidsWatchedPlatformIds.clear();
        railwayPidsWatchedPlatformIds.addAll(normalizedWatchedPlatformIds);
        railwayPidsDirectionHeading = normalizedDirectionHeading;
        sync();
    }

    @Override
    public void setLevel(Level level) {
        super.setLevel(level);

        if (level != null) {
            behavior.onLevelSet(this, level);
            if (supportsLinkMarkers()) {
                onLinkMarkersChanged(linkMarkers());
            }
        }
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);

        placementYaw = snapYaw(tag.getFloat("PlacementYaw"));
        attachFace = loadAttachFace(tag.getString("AttachFace"));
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

        tracksideModelId = tag.contains("TracksideModelId", Tag.TAG_STRING) ? ResourceLocation.tryParse(tag.getString("TracksideModelId")) : null;
        stationSignOverlayId = sanitizeOverlayId(tag.getString("StationSignOverlayId"));
        railwaySignOverlayId = sanitizeOverlayId(tag.getString("RailwaySignOverlayId"));
        railwayPidsOverlayId = sanitizeOverlayId(tag.getString("RailwayPidsOverlayId"));
        railwayPidsModelId = tag.contains("RailwayPidsModelId", Tag.TAG_STRING) ? ResourceLocation.tryParse(tag.getString("RailwayPidsModelId")) : null;
        railwayPidsFirstRow = loadRailwayPidsRow(tag.getCompound("RailwayPidsFirstRow"));
        railwayPidsSecondRow = loadRailwayPidsRow(tag.getCompound("RailwayPidsSecondRow"));
        railwayPidsWatchedPlatformIds.clear();
        railwayPidsWatchedPlatformIds.addAll(loadRailwayPidsWatchedPlatformIds(tag));
        railwayPidsDirectionHeading = normalizeRailwayPidsDirectionHeading(tag.getString("RailwayPidsDirectionHeading"));
        railwayPidsPlatformNumber = tag.getString("RailwayPidsPlatformNumber");

        behavior.load(this, tag);
        behavior.onRailAnchorChanged(this, railAnchor);
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        tag.putFloat("PlacementYaw", placementYaw);
        tag.putString("AttachFace", attachFace.name());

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

        if (tracksideModelId != null) {
            tag.putString("TracksideModelId", tracksideModelId.toString());
        }

        if (isStationSign() && !stationSignOverlayId.isEmpty()) {
            tag.putString("StationSignOverlayId", stationSignOverlayId);
        }

        if (isRailwaySign() && !railwaySignOverlayId.isEmpty()) {
            tag.putString("RailwaySignOverlayId", railwaySignOverlayId);
        }

        if (isRailwayPids()) {
            if (railwayPidsModelId != null) {
                tag.putString("RailwayPidsModelId", railwayPidsModelId.toString());
            }

            if (!railwayPidsOverlayId.isEmpty()) {
                tag.putString("RailwayPidsOverlayId", railwayPidsOverlayId);
            }

            tag.put("RailwayPidsFirstRow", saveRailwayPidsRow(railwayPidsFirstRow));
            tag.put("RailwayPidsSecondRow", saveRailwayPidsRow(railwayPidsSecondRow));
            saveRailwayPidsWatchedPlatformIds(tag, railwayPidsWatchedPlatformIds);
            if (!railwayPidsDirectionHeading.isEmpty()) {
                tag.putString("RailwayPidsDirectionHeading", railwayPidsDirectionHeading);
            }

            if (!railwayPidsPlatformNumber.isEmpty()) {
                tag.putString("RailwayPidsPlatformNumber", railwayPidsPlatformNumber);
            }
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
        if (isRailwayPids()) {
            return Component.translatable("screen.jrm.railway_pids.title");
        }

        return isRailwaySign() ? Component.translatable("screen.jrm.railway_sign_overlay.title") : Component.translatable("screen.jrm.station_sign_overlay.title");
    }

    @Override
    public @Nullable AbstractContainerMenu createMenu(int containerId, Inventory playerInventory, Player player) {
        if (isStationSign()) {
            return new StationSignOverlayMenu(containerId, playerInventory, worldPosition);
        }

        if (isRailwaySign()) {
            return new RailwaySignOverlayMenu(containerId, playerInventory, worldPosition);
        }

        return isRailwayPids() ? new RailwayPidsMenu(containerId, playerInventory, worldPosition) : null;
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

    private static BlockEntityType<? extends ObjModelBlockEntity> resolveBlockEntityType(BlockState state) {
        if (state.getBlock() instanceof ObjModelBlock modelBlock && modelBlock.blockEntityType() != null) {
            return modelBlock.blockEntityType();
        }

        return JRMBlockEntities.objModel;
    }

    private static AttachFace loadAttachFace(String value) {
        if (value == null || value.isBlank()) {
            return AttachFace.FLOOR;
        }

        try {
            return AttachFace.valueOf(value);
        } catch (IllegalArgumentException ignored) {
            return AttachFace.FLOOR;
        }
    }

    private static String sanitizeOverlayId(String value) {
        if (value == null) {
            return "";
        }

        String sanitized = value.trim();
        return sanitized.length() > maxOverlayIdLength ? sanitized.substring(0, maxOverlayIdLength) : sanitized;
    }

    private static String normalizeRailwayPidsDirectionHeading(String directionHeading) {
        return StringUtil.truncateStringIfNecessary(StringUtil.filterText(directionHeading).trim(), maxRailwayPidsDirectionHeadingLength, false);
    }

    private static CompoundTag saveRailwayPidsRow(RailwayPidsRowDisplay rowDisplay) {
        CompoundTag rowTag = new CompoundTag();
        RailwayPidsRowDisplay normalizedRow = rowDisplay != null ? rowDisplay : RailwayPidsRowDisplay.empty();
        rowTag.putString("DestinationName", normalizedRow.destinationName());
        rowTag.putString("RouteName", normalizedRow.routeName());
        rowTag.putString("HourText", normalizedRow.hourText());
        rowTag.putString("MinuteTensText", normalizedRow.minuteTensText());
        rowTag.putString("MinuteOnesText", normalizedRow.minuteOnesText());
        rowTag.putString("NumberText", normalizedRow.numberText());
        rowTag.putString("PlatformText", normalizedRow.platformText());
        rowTag.putString("ServiceType", normalizedRow.serviceType());
        rowTag.putString("ServiceName", normalizedRow.serviceName());
        rowTag.putInt("ServiceBackgroundColor", normalizedRow.serviceBackgroundColor());
        rowTag.putInt("ServiceTextColor", normalizedRow.serviceTextColor());
        rowTag.putLong("EstimatedArrivalTicks", normalizedRow.estimatedArrivalTicks());
        rowTag.putLong("ScheduledArrivalTimeMillis", normalizedRow.scheduledArrivalTimeMillis());
        rowTag.putLong("ScheduledDepartureTimeMillis", normalizedRow.scheduledDepartureTimeMillis());
        return rowTag;
    }

    private static RailwayPidsRowDisplay loadRailwayPidsRow(CompoundTag rowTag) {
        if (rowTag == null || rowTag.isEmpty()) {
            return RailwayPidsRowDisplay.empty();
        }

        return new RailwayPidsRowDisplay(
                rowTag.getString("DestinationName"),
                rowTag.getString("RouteName"),
                rowTag.getString("HourText"),
                rowTag.getString("MinuteTensText"),
                rowTag.getString("MinuteOnesText"),
                rowTag.getString("NumberText"),
                rowTag.getString("PlatformText"),
                rowTag.getString("ServiceType"),
                rowTag.getString("ServiceName"),
                rowTag.getInt("ServiceBackgroundColor"),
                rowTag.getInt("ServiceTextColor"),
                rowTag.getLong("EstimatedArrivalTicks"),
                rowTag.getLong("ScheduledArrivalTimeMillis"),
                rowTag.getLong("ScheduledDepartureTimeMillis")
        );
    }

    private static void saveRailwayPidsWatchedPlatformIds(CompoundTag tag, List<Integer> watchedPlatformIds) {
        int[] watchedIds = watchedPlatformIds == null ? new int[0] : watchedPlatformIds.stream().mapToInt(Integer::intValue).toArray();
        tag.putIntArray("RailwayPidsWatchedPlatformIds", watchedIds);
    }

    private static List<Integer> loadRailwayPidsWatchedPlatformIds(CompoundTag tag) {
        return normalizeRailwayPidsWatchedPlatformIds(tag.getIntArray("RailwayPidsWatchedPlatformIds"));
    }

    private static List<Integer> normalizeRailwayPidsWatchedPlatformIds(List<Integer> watchedPlatformIds) {
        if (watchedPlatformIds == null || watchedPlatformIds.isEmpty()) {
            return List.of();
        }

        List<Integer> normalizedWatchedPlatformIds = new ArrayList<>();
        for (Integer watchedPlatformId : watchedPlatformIds) {
            if (watchedPlatformId == null || watchedPlatformId <= 0 || normalizedWatchedPlatformIds.contains(watchedPlatformId)) {
                continue;
            }

            normalizedWatchedPlatformIds.add(watchedPlatformId);
        }

        return List.copyOf(normalizedWatchedPlatformIds);
    }

    private static List<Integer> normalizeRailwayPidsWatchedPlatformIds(int[] watchedPlatformIds) {
        if (watchedPlatformIds == null || watchedPlatformIds.length == 0) {
            return List.of();
        }

        List<Integer> ids = new ArrayList<>(watchedPlatformIds.length);
        for (int watchedPlatformId : watchedPlatformIds) {
            ids.add(watchedPlatformId);
        }

        return normalizeRailwayPidsWatchedPlatformIds(ids);
    }

    public record RailwayPidsRowDisplay(String destinationName, String routeName, String hourText, String minuteTensText, String minuteOnesText, String numberText, String platformText, String serviceType, String serviceName, int serviceBackgroundColor, int serviceTextColor, long estimatedArrivalTicks, long scheduledArrivalTimeMillis, long scheduledDepartureTimeMillis) {
        public RailwayPidsRowDisplay {
            destinationName = sanitizeRailwayPidsValue(destinationName);
            routeName = sanitizeRailwayPidsValue(routeName);
            hourText = sanitizeRailwayPidsValue(hourText);
            minuteTensText = sanitizeRailwayPidsValue(minuteTensText);
            minuteOnesText = sanitizeRailwayPidsValue(minuteOnesText);
            numberText = sanitizeRailwayPidsValue(numberText);
            platformText = sanitizeRailwayPidsValue(platformText);
            serviceType = sanitizeRailwayPidsValue(serviceType);
            serviceName = sanitizeRailwayPidsValue(serviceName);
            serviceBackgroundColor &= 0xFFFFFF;
            serviceTextColor &= 0xFFFFFF;
            estimatedArrivalTicks = Math.max(-1L, estimatedArrivalTicks);
            scheduledArrivalTimeMillis = Math.max(-1L, scheduledArrivalTimeMillis);
            scheduledDepartureTimeMillis = Math.max(-1L, scheduledDepartureTimeMillis);
        }

        public static RailwayPidsRowDisplay empty() {
            return new RailwayPidsRowDisplay("", "", "", "", "", "", "", "", "", ScenarioTrainDriverRegistry.defaultServiceBackgroundColor(), ScenarioTrainDriverRegistry.defaultServiceTextColor(), -1L, -1L, -1L);
        }

        private static String sanitizeRailwayPidsValue(String value) {
            return value == null ? "" : value.trim();
        }
    }
}
