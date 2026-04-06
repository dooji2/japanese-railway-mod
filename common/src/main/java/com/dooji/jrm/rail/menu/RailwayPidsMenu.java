package com.dooji.jrm.rail.menu;

import com.dooji.jrm.registry.JRMMenus;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.DataSlot;
import net.minecraft.world.item.ItemStack;

public class RailwayPidsMenu extends AbstractContainerMenu {
    private final DataSlot blockPosX = DataSlot.standalone();
    private final DataSlot blockPosY = DataSlot.standalone();
    private final DataSlot blockPosZ = DataSlot.standalone();

    public RailwayPidsMenu(int containerId, Inventory playerInventory) {
        super(JRMMenus.railwayPids, containerId);
        addDataSlot(blockPosX);
        addDataSlot(blockPosY);
        addDataSlot(blockPosZ);
    }

    public RailwayPidsMenu(int containerId, Inventory playerInventory, BlockPos blockPos) {
        this(containerId, playerInventory);
        blockPosX.set(blockPos.getX());
        blockPosY.set(blockPos.getY());
        blockPosZ.set(blockPos.getZ());
    }

    public BlockPos getBlockPos() {
        return new BlockPos(blockPosX.get(), blockPosY.get(), blockPosZ.get());
    }

    @Override
    public ItemStack quickMoveStack(Player player, int index) {
        return ItemStack.EMPTY;
    }

    @Override
    public boolean stillValid(Player player) {
        return player.blockPosition().distSqr(getBlockPos()) <= 64.0;
    }
}
