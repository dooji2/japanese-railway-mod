package com.dooji.jrm.item;

import com.dooji.jrm.registry.JRMEntities;
import com.dooji.jrm.entity.TrainBogieEntity;
import com.dooji.jrm.train.TrainDefinition;
import com.dooji.jrm.entity.TrainEntity;
import com.dooji.jrm.train.TrainRegistry;
import com.dooji.jrm.rail.RailAnchor;
import com.dooji.jrm.rail.RailGeometry;
import com.dooji.jrm.rail.RailHit;
import com.dooji.jrm.rail.RailQuery;
import com.dooji.jrm.rail.RailSegment;
import com.dooji.jrm.rail.RailTrace;
import com.dooji.jrm.rail.RailNodeBlockEntity;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

public class TrainItem extends Item {
    private static final double rayDistance = 10.0;
    private static final double rayRadius = 0.8;

    public TrainItem(Properties properties) {
        super(properties);
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        InteractionResult result = trySpawn(level, player, stack);
        return new InteractionResultHolder<>(result, stack);
    }

    @Override
    public InteractionResult useOn(UseOnContext context) {
        Level level = context.getLevel();
        Player player = context.getPlayer();
        if (player == null) {
            return InteractionResult.FAIL;
        }

        return trySpawn(level, player, context.getItemInHand());
    }

    private InteractionResult trySpawn(Level level, Player player, ItemStack stack) {
        if (level.isClientSide) {
            return InteractionResult.SUCCESS;
        }

        Vec3 origin = player.getEyePosition();
        Vec3 lookDirection = player.getLookAngle();
        RailHit railHit = RailQuery.raycast(level, origin, lookDirection, rayDistance, rayRadius);
        if (railHit == null) {
            return InteractionResult.FAIL;
        }

        TrainDefinition def = TrainRegistry.getDefault();
        RailSegment railSegment = railHit.railSegment();
        RailTrace railTrace = RailTrace.build(railSegment, RailTrace.sampleCount(railSegment));
        double segmentLength = railTrace.length();
        double centerDistanceAlong = railHit.bestDistanceAlong();
        RailGeometry.RailCant cant = RailNodeBlockEntity.getSegmentCant(level, railSegment);
        RailGeometry.RailSample centerSample = railTrace.sampleAtDistance(centerDistanceAlong, cant);
        int directionSign = resolveForwardSign(centerSample.tangent(), lookDirection);
        double frontOffset = def.resolvedFrontOffset();
        double rearOffset = def.resolvedRearOffset();
        double frontDistanceAlong = centerDistanceAlong + frontOffset * directionSign;
        double rearDistanceAlong = centerDistanceAlong + rearOffset * directionSign;
        double minDistanceAlong = Math.min(frontDistanceAlong, rearDistanceAlong);
        double maxDistanceAlong = Math.max(frontDistanceAlong, rearDistanceAlong);

        if (minDistanceAlong < 0.0 || maxDistanceAlong > segmentLength) {
            return InteractionResult.FAIL;
        }

        Vec3 frontPos = railTrace.sampleAtDistance(frontDistanceAlong, cant).position();
        Vec3 rearPos = railTrace.sampleAtDistance(rearDistanceAlong, cant).position();

        double railHeight = RailNodeBlockEntity.getSegmentRailHeight(level, railSegment);
        double bodyBaseY = Math.min(frontPos.y, rearPos.y) + railHeight + def.trackHeightOffset();
        double halfWidth = def.bodyWidth() * 0.5;

        double minX = Math.min(frontPos.x, rearPos.x) - halfWidth;
        double minY = bodyBaseY;
        double minZ = Math.min(frontPos.z, rearPos.z) - halfWidth;
        double maxX = Math.max(frontPos.x, rearPos.x) + halfWidth;
        double maxY = bodyBaseY + def.bodyHeight();
        double maxZ = Math.max(frontPos.z, rearPos.z) + halfWidth;

        AABB aabb = new AABB(minX, minY, minZ, maxX, maxY, maxZ);
        if (!level.noCollision(aabb)) {
            return InteractionResult.FAIL;
        }

        if (!level.getEntitiesOfClass(TrainEntity.class, aabb.inflate(2.0)).isEmpty()) {
            return InteractionResult.FAIL;
        }

        if (!level.getEntitiesOfClass(TrainBogieEntity.class, aabb.inflate(2.0)).isEmpty()) {
            return InteractionResult.FAIL;
        }

        RailAnchor railAnchor = new RailAnchor(railSegment.startPos(), railSegment.endPos(), railSegment.startFacing(), railSegment.endFacing(), centerDistanceAlong);
        TrainEntity train = new TrainEntity(JRMEntities.train, level);

        train.setRuntimeDefinition(def);
        train.setTrainType(def.id());
        train.setCouplerOffsets(def.couplerFrontOffset(), def.couplerRearOffset());
        train.control().setForwardSign(directionSign);
        train.setRailHeight(railHeight);
        train.setAnchor(railAnchor);
        train.rail().initializePlacement(railTrace, frontDistanceAlong, rearDistanceAlong);

        if (!train.rail().spawnBogies()) {
            return InteractionResult.FAIL;
        }

        boolean added = level.addFreshEntity(train);
        if (!added) {
            train.rail().discardBogies();
            return InteractionResult.FAIL;
        }

        if (!player.getAbilities().instabuild) {
            stack.shrink(1);
        }

        return InteractionResult.SUCCESS;
    }

    private static int resolveForwardSign(Vec3 tangent, Vec3 lookDirection) {
        Vec3 horizontalTangent = new Vec3(tangent.x, 0.0, tangent.z);
        Vec3 horizontalLookDirection = new Vec3(lookDirection.x, 0.0, lookDirection.z);
        if (horizontalTangent.lengthSqr() < 1e-9 || horizontalLookDirection.lengthSqr() < 1e-9) {
            return 1;
        }

        double dot = horizontalTangent.normalize().dot(horizontalLookDirection.normalize());
        return dot >= 0.0 ? 1 : -1;
    }
}
