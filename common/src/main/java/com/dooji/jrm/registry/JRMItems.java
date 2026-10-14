package com.dooji.jrm.registry;

import com.dooji.jrm.item.TrainItem;
import com.dooji.jrm.item.WrenchItem;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;

public class JRMItems {
    public static final Item railNode = new BlockItem(JRMBlocks.railNode, new Item.Properties());
    public static final Item directionalSpeedLimitSign = new BlockItem(JRMBlocks.directionalSpeedLimitSign, new Item.Properties());

    public static final Item signalLed1 = new BlockItem(JRMBlocks.signalLed1, new Item.Properties());
    public static final Item signalLed2 = new BlockItem(JRMBlocks.signalLed2, new Item.Properties());
    public static final Item railroadCrossing = new BlockItem(JRMBlocks.railroadCrossing, new Item.Properties());
    public static final Item atsSBeacon = new BlockItem(JRMBlocks.atsSBeacon, new Item.Properties());
    public static final Item atsPBeacon = new BlockItem(JRMBlocks.atsPBeacon, new Item.Properties());
    public static final Item atsPStopBeacon = new BlockItem(JRMBlocks.atsPStopBeacon, new Item.Properties());
    public static final Item sign1 = new BlockItem(JRMBlocks.sign1, new Item.Properties());
    public static final Item stationSignTop = new BlockItem(JRMBlocks.stationSignTop, new Item.Properties());
    public static final Item stationSignEntrance = new BlockItem(JRMBlocks.stationSignEntrance, new Item.Properties());
    public static final Item fluorescentLightCeiling = new BlockItem(JRMBlocks.fluorescentLightCeiling, new Item.Properties());
    public static final Item railwaySign = new BlockItem(JRMBlocks.railwaySign, new Item.Properties());
    public static final Item railwayPids1980 = new BlockItem(JRMBlocks.railwayPids1980, new Item.Properties());
    public static final Item lcdRailwayPids = new BlockItem(JRMBlocks.lcdRailwayPids, new Item.Properties());
    public static final Item canopyPole = new BlockItem(JRMBlocks.canopyPole, new Item.Properties());
    public static final Item canopyPoleFascia = new BlockItem(JRMBlocks.canopyPoleFascia, new Item.Properties());
    public static final Item canopyPoleFasciaTeeSouth = new BlockItem(JRMBlocks.canopyPoleFasciaTeeSouth, new Item.Properties());
    public static final Item canopyPoleFasciaCross = new BlockItem(JRMBlocks.canopyPoleFasciaCross, new Item.Properties());
    public static final Item canopyRoof = new BlockItem(JRMBlocks.canopyRoof, new Item.Properties());
    public static final Item canopySoffitTall = new BlockItem(JRMBlocks.canopySoffitTall, new Item.Properties());
    public static final Item canopySoffitShort = new BlockItem(JRMBlocks.canopySoffitShort, new Item.Properties());
    public static final Item canopyFascia = new BlockItem(JRMBlocks.canopyFascia, new Item.Properties());
    public static final Item canopyFasciaCornerSw = new BlockItem(JRMBlocks.canopyFasciaCornerSw, new Item.Properties());
    public static final Item canopyFasciaCornerNw = new BlockItem(JRMBlocks.canopyFasciaCornerNw, new Item.Properties());
    public static final Item canopyFasciaCornerSe = new BlockItem(JRMBlocks.canopyFasciaCornerSe, new Item.Properties());
    public static final Item canopyFasciaCornerNe = new BlockItem(JRMBlocks.canopyFasciaCornerNe, new Item.Properties());
    public static final Item canopyFasciaTeeNorthTall = new BlockItem(JRMBlocks.canopyFasciaTeeNorthTall, new Item.Properties());
    public static final Item canopyFasciaTeeSouthTall = new BlockItem(JRMBlocks.canopyFasciaTeeSouthTall, new Item.Properties());
    public static final Item canopyFasciaTeeSouthShort = new BlockItem(JRMBlocks.canopyFasciaTeeSouthShort, new Item.Properties());
    public static final Item canopyFasciaTeeNorthShort = new BlockItem(JRMBlocks.canopyFasciaTeeNorthShort, new Item.Properties());
    public static final Item canopyFasciaCross = new BlockItem(JRMBlocks.canopyFasciaCross, new Item.Properties());
    public static final Item stationFence = new BlockItem(JRMBlocks.stationFence, new Item.Properties());
    public static final Item stationFenceCorner = new BlockItem(JRMBlocks.stationFenceCorner, new Item.Properties());
    public static final Item bench1 = new BlockItem(JRMBlocks.bench1, new Item.Properties());
    public static final Item bench2 = new BlockItem(JRMBlocks.bench2, new Item.Properties());
    public static final Item bench3 = new BlockItem(JRMBlocks.bench3, new Item.Properties());
    public static final Item platformBlock1 = new BlockItem(JRMBlocks.platformBlock1, new Item.Properties());
    public static final Item platformBlock2 = new BlockItem(JRMBlocks.platformBlock2, new Item.Properties());
    public static final Item platformBlock3 = new BlockItem(JRMBlocks.platformBlock3, new Item.Properties());
    public static final Item platformBlock4 = new BlockItem(JRMBlocks.platformBlock4, new Item.Properties());
    public static final Item concrete1 = new BlockItem(JRMBlocks.concrete1, new Item.Properties());
    public static final Item concrete2 = new BlockItem(JRMBlocks.concrete2, new Item.Properties());
    public static final Item concrete3 = new BlockItem(JRMBlocks.concrete3, new Item.Properties());
    public static final Item concreteBottom = new BlockItem(JRMBlocks.concreteBottom, new Item.Properties());
    public static final Item interiorCeiling = new BlockItem(JRMBlocks.interiorCeiling, new Item.Properties());
    public static final Item interiorCeilingRoof = new BlockItem(JRMBlocks.interiorCeilingRoof, new Item.Properties());
    public static final Item stationCeiling = new BlockItem(JRMBlocks.stationCeiling, new Item.Properties());

    public static final Item train = new TrainItem(new Item.Properties().stacksTo(1));
    public static final Item wrench = new WrenchItem(new Item.Properties().stacksTo(1));
    public static final Item scenarioEditor = new Item(new Item.Properties().stacksTo(1));
    public static final Item catenaryWire = new Item(new Item.Properties().stacksTo(1));
    public static final Item auxiliaryWire = new Item(new Item.Properties().stacksTo(1));
}
