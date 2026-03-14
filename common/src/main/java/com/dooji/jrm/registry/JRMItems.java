package com.dooji.jrm.registry;

import com.dooji.jrm.item.TrainItem;
import com.dooji.jrm.item.WrenchItem;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;

public class JRMItems {
    public static final Item railNode = new BlockItem(JRMBlocks.railNode, new Item.Properties());
    public static final Item speedLimitSign = new BlockItem(JRMBlocks.speedLimitSign, new Item.Properties());
    public static final Item directionalSpeedLimitSign = new BlockItem(JRMBlocks.directionalSpeedLimitSign, new Item.Properties());

    public static final Item signalLed1 = new BlockItem(JRMBlocks.signalLed1, new Item.Properties());
    public static final Item railroadCrossing = new BlockItem(JRMBlocks.railroadCrossing, new Item.Properties());
    public static final Item atsSBeacon = new BlockItem(JRMBlocks.atsSBeacon, new Item.Properties());
    public static final Item sign1 = new BlockItem(JRMBlocks.sign1, new Item.Properties());

    public static final Item train = new TrainItem(new Item.Properties().stacksTo(1));
    public static final Item wrench = new WrenchItem(new Item.Properties().stacksTo(1));
}
