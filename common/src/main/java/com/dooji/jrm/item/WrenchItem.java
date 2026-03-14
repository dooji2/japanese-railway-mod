package com.dooji.jrm.item;

import com.dooji.jrm.network.OpenModelPickerScreenPayload;
import com.dooji.jrm.platform.Services;
import com.dooji.jrm.rail.RailHit;
import com.dooji.jrm.rail.RailQuery;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

public class WrenchItem extends Item {
    private static final double rayDistance = 10.0;
    private static final double rayRadius = 0.8;

    public WrenchItem(Properties properties) {
        super(properties);
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        InteractionResult result = tryOpenModelPicker(level, player);
        return new InteractionResultHolder<>(result, stack);
    }

    @Override
    public InteractionResult useOn(UseOnContext context) {
        Level level = context.getLevel();
        Player player = context.getPlayer();
        if (player == null) {
            return InteractionResult.FAIL;
        }

        return tryOpenModelPicker(level, player);
    }

    private InteractionResult tryOpenModelPicker(Level level, Player player) {
        Vec3 origin = player.getEyePosition();
        Vec3 lookDirection = player.getLookAngle();
        RailHit railHit = RailQuery.raycast(level, origin, lookDirection, rayDistance, rayRadius);
        if (railHit == null) {
            return InteractionResult.FAIL;
        }

        if (level.isClientSide) {
            Services.PLATFORM.sendToServer(OpenModelPickerScreenPayload.forRail(railHit.railSegment()));
        }

        return InteractionResult.SUCCESS;
    }
}
