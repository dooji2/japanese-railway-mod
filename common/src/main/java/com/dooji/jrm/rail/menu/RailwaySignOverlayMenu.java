package com.dooji.jrm.rail.menu;

import com.dooji.jrm.registry.JRMMenus;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.DataSlot;
import net.minecraft.world.item.ItemStack;

public class RailwaySignOverlayMenu extends AbstractContainerMenu {
    private final DataSlot signPosX = DataSlot.standalone();
    private final DataSlot signPosY = DataSlot.standalone();
    private final DataSlot signPosZ = DataSlot.standalone();

    public RailwaySignOverlayMenu(int containerId, Inventory playerInventory) {
        super(JRMMenus.railwaySignOverlay, containerId);
        addDataSlot(signPosX);
        addDataSlot(signPosY);
        addDataSlot(signPosZ);
    }

    public RailwaySignOverlayMenu(int containerId, Inventory playerInventory, BlockPos signPos) {
        this(containerId, playerInventory);
        signPosX.set(signPos.getX());
        signPosY.set(signPos.getY());
        signPosZ.set(signPos.getZ());
    }

    public BlockPos getSignPos() {
        return new BlockPos(signPosX.get(), signPosY.get(), signPosZ.get());
    }

    @Override
    public ItemStack quickMoveStack(Player player, int index) {
        return ItemStack.EMPTY;
    }

    @Override
    public boolean stillValid(Player player) {
        return player.blockPosition().distSqr(getSignPos()) <= 64.0;
    }
}
