package com.dooji.jrm.obj.behavior;

import com.dooji.jrm.client.obj.ObjModel;
import com.dooji.jrm.client.obj.ObjTransform;
import com.dooji.jrm.client.sound.RailCrossingSoundManager;
import com.dooji.jrm.obj.ObjCrossingBlock;
import com.dooji.jrm.obj.ObjModelBlock;
import com.dooji.jrm.obj.ObjModelBlockEntity;
import com.dooji.jrm.rail.RailCrossingRegistry;
import com.dooji.jrm.scenario.ScenarioLinkMarkerRegistry.LinkMarker;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.util.Mth;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

public class CrossingBehavior implements ObjBlockBehavior {
    private final String[] ledPartNames;
    private final int[] ledColors;
    private final boolean tintOffWhenOff;
    private final int offTintColor;

    private final ObjCrossingBlock.BarrierAxis barrierAxis;
    private final boolean barrierInvert;
    private final float barrierAngleOffsetDegrees;

    private boolean pendingCrossingRegister = true;
    private boolean crossingActive;

    private float barrierAngleDegrees;
    private float barrierAngleDegreesPrevious;
    private boolean barrierInitialized;
    private boolean crossingActiveClientPrevious;

    private long barrierAnimationStartTick;
    private float barrierAnimationStartDegrees;
    private float barrierAnimationTargetDegrees;
    private float barrierAnimationDurationTicks;

    public CrossingBehavior(ObjCrossingBlock crossingBlock) {
        ledPartNames = crossingBlock.getLedPartNames();
        ledColors = crossingBlock.getLedColors();
        tintOffWhenOff = crossingBlock.tintOffWhenOff();
        offTintColor = crossingBlock.offTintColor();
        barrierAxis = crossingBlock.barrierAxis();
        barrierInvert = crossingBlock.barrierInvert();
        barrierAngleOffsetDegrees = crossingBlock.barrierAngleOffsetDeg();
    }

    @Override
    public void initialize(ObjModelBlockEntity blockEntity, ObjModelBlock block) {
        blockEntity.configureLeds(ledPartNames, ledColors, tintOffWhenOff, offTintColor);
    }

    @Override
    public void onPlacementYawChanged(ObjModelBlockEntity blockEntity) {
        pendingCrossingRegister = true;
    }

    @Override
    public void onLinkMarkersChanged(ObjModelBlockEntity blockEntity, List<LinkMarker> linkMarkers) {
        pendingCrossingRegister = false;

        Level level = blockEntity.getLevel();
        if (level == null || level.isClientSide) {
            return;
        }

        RailCrossingRegistry.get(level).updateCrossing(level, blockEntity.getBlockPos());
    }

    @Override
    public void tickServer(ObjModelBlockEntity blockEntity) {
        Level level = blockEntity.getLevel();
        if (level == null || level.isClientSide) {
            return;
        }

        if (pendingCrossingRegister) {
            onLinkMarkersChanged(blockEntity, blockEntity.linkMarkers());
        }

        boolean nextCrossingActive = RailCrossingRegistry.get(level).isActive(level, blockEntity.getBlockPos());
        if (nextCrossingActive != crossingActive) {
            crossingActive = nextCrossingActive;
            blockEntity.syncToClient();
        }
    }

    @Override
    public void tickClient(ObjModelBlockEntity blockEntity) {
        Level level = blockEntity.getLevel();
        if (level == null || !level.isClientSide) {
            return;
        }

        RailCrossingSoundManager.updateForRender(blockEntity);

        barrierAngleDegreesPrevious = barrierAngleDegrees;
        float targetAngleDegrees = crossingActive ? 90.0f : 0.0f;

        if (!barrierInitialized) {
            barrierInitialized = true;
            crossingActiveClientPrevious = crossingActive;
            barrierAngleDegrees = targetAngleDegrees;
            barrierAngleDegreesPrevious = barrierAngleDegrees;
            barrierAnimationStartTick = level.getGameTime();
            barrierAnimationStartDegrees = barrierAngleDegrees;
            barrierAnimationTargetDegrees = barrierAngleDegrees;
            barrierAnimationDurationTicks = 0.0f;
        }

        if (crossingActive != crossingActiveClientPrevious) {
            crossingActiveClientPrevious = crossingActive;
            barrierAnimationStartTick = level.getGameTime();
            barrierAnimationStartDegrees = barrierAngleDegrees;
            barrierAnimationTargetDegrees = targetAngleDegrees;
            barrierAnimationDurationTicks = crossingActive ? 240.0f : 60.0f;
        }

        if (barrierAnimationDurationTicks > 0.0f) {
            float progress = (level.getGameTime() - barrierAnimationStartTick) / barrierAnimationDurationTicks;
            progress = Mth.clamp(progress, 0.0f, 1.0f);
            float easedProgress = progress * progress * (3.0f - 2.0f * progress);
            barrierAngleDegrees = Mth.lerp(easedProgress, barrierAnimationStartDegrees, barrierAnimationTargetDegrees);

            if (progress >= 1.0f) {
                barrierAngleDegrees = barrierAnimationTargetDegrees;
                barrierAnimationDurationTicks = 0.0f;
            }
        } else {
            barrierAngleDegrees = targetAngleDegrees;
        }

        barrierAngleDegrees = Mth.clamp(barrierAngleDegrees, -10.0f, 100.0f);

        if (ledPartNames.length < 2) {
            return;
        }

        boolean firstLampOn = false;
        boolean secondLampOn = false;

        if (crossingActive) {
            firstLampOn = isFirstLampPhase(level.getGameTime());
            secondLampOn = !firstLampOn;
        }

        boolean changed = false;
        changed |= blockEntity.setLedStateInternal(ledPartNames[0], firstLampOn);
        changed |= blockEntity.setLedStateInternal(ledPartNames[1], secondLampOn);

        if (!crossingActive) {
            for (int ledIndex = 2; ledIndex < ledPartNames.length; ledIndex++) {
                changed |= blockEntity.setLedStateInternal(ledPartNames[ledIndex], false);
            }
        }

        if (changed) {
            blockEntity.markDirty();
        }
    }

    public static boolean isFirstLampPhase(long gameTime) {
        return ((gameTime / 10L) & 1L) == 0L;
    }

    @Override
    public void load(ObjModelBlockEntity blockEntity, CompoundTag tag) {
        pendingCrossingRegister = true;

        boolean nextCrossingActive = tag.getBoolean("CrossingActive");
        if (!barrierInitialized) {
            crossingActive = nextCrossingActive;
            crossingActiveClientPrevious = crossingActive;
            barrierAngleDegrees = crossingActive ? 90.0f : 0.0f;
            barrierAngleDegreesPrevious = barrierAngleDegrees;

            Level level = blockEntity.getLevel();
            if (level != null) {
                barrierAnimationStartTick = level.getGameTime();
            } else {
                barrierAnimationStartTick = 0L;
            }

            barrierAnimationStartDegrees = barrierAngleDegrees;
            barrierAnimationTargetDegrees = barrierAngleDegrees;
            barrierAnimationDurationTicks = 0.0f;
            barrierInitialized = true;
            return;
        }

        crossingActive = nextCrossingActive;
    }

    @Override
    public void save(ObjModelBlockEntity blockEntity, CompoundTag tag) {
        tag.putBoolean("CrossingActive", crossingActive);
    }

    @Override
    public void onRemoved(ObjModelBlockEntity blockEntity) {
        Level level = blockEntity.getLevel();
        if (level != null && !level.isClientSide) {
            RailCrossingRegistry.get(level).removeCrossing(blockEntity.getBlockPos());
        }
    }

    @Override
    public Map<String, ObjTransform> buildPartTransforms(ObjModel model, ObjModelBlockEntity blockEntity, float partialTick) {
        Vec3 pivot = findBarrierPivot(model.partBounds());

        float angleDegrees = getBarrierAngleDegrees(partialTick);
        if (!barrierInvert) {
            angleDegrees = -angleDegrees;
        }

        angleDegrees += barrierAngleOffsetDegrees;

        Vec3 rotation = switch (barrierAxis) {
            case X -> new Vec3(angleDegrees, 0.0, 0.0);
            case Y -> new Vec3(0.0, angleDegrees, 0.0);
            case Z -> new Vec3(0.0, 0.0, angleDegrees);
        };

        ObjTransform partTransform = new ObjTransform(Vec3.ZERO, rotation, pivot);
        Map<String, ObjTransform> transforms = new HashMap<>();

        for (String partName : model.partBounds().keySet()) {
            String partNameLowerCase = partName.toLowerCase(Locale.ROOT);
            if (!partNameLowerCase.startsWith("barrier")) {
                continue;
            }

            transforms.put(partName, partTransform);
        }

        return transforms;
    }

    @Override
    public boolean isCrossingActive() {
        return crossingActive;
    }

    @Override
    public float getBarrierAngleDegrees(float partialTick) {
        return barrierAngleDegreesPrevious + (barrierAngleDegrees - barrierAngleDegreesPrevious) * partialTick;
    }

    private static Vec3 findBarrierPivot(Map<String, ObjModel.Bounds> partsByName) {
        ObjModel.Bounds barrierPivotBounds = findBoundsIgnoreCase(partsByName, "barrier_pivot");
        if (barrierPivotBounds == null) {
            barrierPivotBounds = findBoundsIgnoreCase(partsByName, "barrier_anchor");
        }

        if (barrierPivotBounds == null) {
            barrierPivotBounds = findBoundsIgnoreCase(partsByName, "barrier_hinge");
        }

        if (barrierPivotBounds != null) {
            return new Vec3(
                    (barrierPivotBounds.minX() + barrierPivotBounds.maxX()) * 0.5,
                    (barrierPivotBounds.minY() + barrierPivotBounds.maxY()) * 0.5,
                    (barrierPivotBounds.minZ() + barrierPivotBounds.maxZ()) * 0.5
            );
        }

        return new Vec3(-0.46466, 0.628716, 1.22864);
    }

    private static ObjModel.Bounds findBoundsIgnoreCase(Map<String, ObjModel.Bounds> partsByName, String targetPartName) {
        for (Map.Entry<String, ObjModel.Bounds> entry : partsByName.entrySet()) {
            if (entry.getKey().equalsIgnoreCase(targetPartName)) {
                return entry.getValue();
            }
        }
        
        return null;
    }
}
