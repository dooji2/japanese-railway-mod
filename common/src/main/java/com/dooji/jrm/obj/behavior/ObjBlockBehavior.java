package com.dooji.jrm.obj.behavior;

import com.dooji.jrm.client.obj.ObjModel;
import com.dooji.jrm.client.obj.ObjTransform;
import com.dooji.jrm.obj.ObjModelBlock;
import com.dooji.jrm.obj.ObjModelBlockEntity;
import com.dooji.jrm.rail.RailAnchor;
import com.dooji.jrm.scenario.ScenarioLinkMarkerRegistry.LinkMarker;
import com.dooji.jrm.signal.RailSignalRegistry.SignalRouteAspects;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import org.jetbrains.annotations.Nullable;

import java.util.List;
import java.util.Map;

public interface ObjBlockBehavior {
    ObjBlockBehavior EMPTY = new ObjBlockBehavior() {};

    default void initialize(ObjModelBlockEntity blockEntity, ObjModelBlock block) {
    }

    default void onPlacementYawChanged(ObjModelBlockEntity blockEntity) {
    }

    default void onPlaced(ObjModelBlockEntity blockEntity, LivingEntity placer, ItemStack stack) {
    }

    default void onRailAnchorChanged(ObjModelBlockEntity blockEntity, @Nullable RailAnchor railAnchor) {
    }

    default void onLinkMarkersChanged(ObjModelBlockEntity blockEntity, List<LinkMarker> linkMarkers) {
    }

    default void onLevelSet(ObjModelBlockEntity blockEntity, Level level) {
    }

    default void tickServer(ObjModelBlockEntity blockEntity) {
    }

    default void tickClient(ObjModelBlockEntity blockEntity) {
    }

    default void load(ObjModelBlockEntity blockEntity, CompoundTag tag) {
    }

    default void save(ObjModelBlockEntity blockEntity, CompoundTag tag) {
    }

    default void onRemoved(ObjModelBlockEntity blockEntity) {
    }

    default Map<String, ObjTransform> buildPartTransforms(ObjModel model, ObjModelBlockEntity blockEntity, float partialTick) {
        return Map.of();
    }

    default @Nullable SignalRouteAspects signalAspects(ObjModelBlockEntity blockEntity) {
        return null;
    }

    default boolean isCrossingActive() {
        return false;
    }

    default float getBarrierAngleDegrees(float partialTick) {
        return 0.0f;
    }
}
