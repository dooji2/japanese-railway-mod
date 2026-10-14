package com.dooji.jrm;

import com.dooji.jrm.entity.TrainBogieEntity;
import com.dooji.jrm.entity.TrainDriverEntity;
import com.dooji.jrm.entity.TrainEntity;
import com.dooji.jrm.entity.TrainSeatEntity;
import com.dooji.jrm.obj.ObjModelBlockEntity;
import com.dooji.jrm.rail.RailNodeBlockEntity;
import com.dooji.jrm.rail.block.DirectionalSpeedLimitSignBlockEntity;
import com.dooji.jrm.rail.menu.RailwayPidsMenu;
import com.dooji.jrm.rail.menu.RailwaySignOverlayMenu;
import com.dooji.jrm.rail.menu.StationSignOverlayMenu;
import com.dooji.jrm.rail.menu.SpeedLimitSignMenu;
import com.dooji.jrm.registry.JRMBlockEntities;
import com.dooji.jrm.registry.JRMBlocks;
import com.dooji.jrm.registry.JRMEntities;
import com.dooji.jrm.registry.JRMItems;
import com.dooji.jrm.registry.JRMMenus;
import net.fabricmc.fabric.api.itemgroup.v1.FabricItemGroup;
import net.fabricmc.fabric.api.object.builder.v1.entity.FabricDefaultAttributeRegistry;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.flag.FeatureFlags;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntityType;

public class JRMFabricRegistries {
    private static final ResourceLocation railwayTabId = ResourceLocation.fromNamespaceAndPath(Constants.MOD_ID, "railway");
    private static final ResourceLocation buildingTabId = ResourceLocation.fromNamespaceAndPath(Constants.MOD_ID, "building");

    public static void init() {
        ResourceLocation railId = resourceId("rail_node");
        registerBlockWithItem(railId, JRMBlocks.railNode, JRMItems.railNode);

        ResourceLocation directionalSpeedLimitId = resourceId("speed_limit_sign_directional");
        registerBlockWithItem(directionalSpeedLimitId, JRMBlocks.directionalSpeedLimitSign, JRMItems.directionalSpeedLimitSign);

        ResourceLocation signalLedId = resourceId("signal_led_1");
        registerBlockWithItem(signalLedId, JRMBlocks.signalLed1, JRMItems.signalLed1);

        ResourceLocation signalLed2Id = resourceId("signal_led_2");
        registerBlockWithItem(signalLed2Id, JRMBlocks.signalLed2, JRMItems.signalLed2);

        ResourceLocation railroadCrossingId = resourceId("railroad_crossing");
        registerBlockWithItem(railroadCrossingId, JRMBlocks.railroadCrossing, JRMItems.railroadCrossing);

        ResourceLocation atsBeaconId = resourceId("ats_s");
        registerBlockWithItem(atsBeaconId, JRMBlocks.atsSBeacon, JRMItems.atsSBeacon);

        ResourceLocation atsPBeaconId = resourceId("ats_p");
        registerBlockWithItem(atsPBeaconId, JRMBlocks.atsPBeacon, JRMItems.atsPBeacon);

        ResourceLocation atsPStopBeaconId = resourceId("ats_p_stop");
        registerBlockWithItem(atsPStopBeaconId, JRMBlocks.atsPStopBeacon, JRMItems.atsPStopBeacon);

        ResourceLocation signId = resourceId("sign_1");
        registerBlockWithItem(signId, JRMBlocks.sign1, JRMItems.sign1);

        ResourceLocation stationSignTopId = resourceId("station_sign_top");
        registerBlockWithItem(stationSignTopId, JRMBlocks.stationSignTop, JRMItems.stationSignTop);

        ResourceLocation stationSignEntranceId = resourceId("station_sign_entrance");
        registerBlockWithItem(stationSignEntranceId, JRMBlocks.stationSignEntrance, JRMItems.stationSignEntrance);

        ResourceLocation fluorescentLightCeilingId = resourceId("fluorescent_light_ceiling");
        registerBlockWithItem(fluorescentLightCeilingId, JRMBlocks.fluorescentLightCeiling, JRMItems.fluorescentLightCeiling);

        ResourceLocation railwaySignId = resourceId("railway_sign");
        registerBlockWithItem(railwaySignId, JRMBlocks.railwaySign, JRMItems.railwaySign);

        ResourceLocation railwayPids1980Id = resourceId("railway_pids_1980");
        registerBlockWithItem(railwayPids1980Id, JRMBlocks.railwayPids1980, JRMItems.railwayPids1980);

        ResourceLocation lcdRailwayPidsId = resourceId("lcd_railway_pids");
        registerBlockWithItem(lcdRailwayPidsId, JRMBlocks.lcdRailwayPids, JRMItems.lcdRailwayPids);

        ResourceLocation canopyPoleId = resourceId("canopy_pole");
        registerBlockWithItem(canopyPoleId, JRMBlocks.canopyPole, JRMItems.canopyPole);

        ResourceLocation canopyPoleFasciaId = resourceId("canopy_pole_fascia");
        registerBlockWithItem(canopyPoleFasciaId, JRMBlocks.canopyPoleFascia, JRMItems.canopyPoleFascia);

        ResourceLocation canopyPoleFasciaTeeSouthId = resourceId("canopy_pole_fascia_tee_south");
        registerBlockWithItem(canopyPoleFasciaTeeSouthId, JRMBlocks.canopyPoleFasciaTeeSouth, JRMItems.canopyPoleFasciaTeeSouth);

        ResourceLocation canopyPoleFasciaCrossId = resourceId("canopy_pole_fascia_cross");
        registerBlockWithItem(canopyPoleFasciaCrossId, JRMBlocks.canopyPoleFasciaCross, JRMItems.canopyPoleFasciaCross);

        ResourceLocation canopyRoofId = resourceId("canopy_roof");
        registerBlockWithItem(canopyRoofId, JRMBlocks.canopyRoof, JRMItems.canopyRoof);

        ResourceLocation canopySoffitTallId = resourceId("canopy_soffit_tall");
        registerBlockWithItem(canopySoffitTallId, JRMBlocks.canopySoffitTall, JRMItems.canopySoffitTall);

        ResourceLocation canopySoffitShortId = resourceId("canopy_soffit_short");
        registerBlockWithItem(canopySoffitShortId, JRMBlocks.canopySoffitShort, JRMItems.canopySoffitShort);

        ResourceLocation canopyFasciaId = resourceId("canopy_fascia");
        registerBlockWithItem(canopyFasciaId, JRMBlocks.canopyFascia, JRMItems.canopyFascia);

        ResourceLocation canopyFasciaCornerSwId = resourceId("canopy_fascia_corner_sw");
        registerBlockWithItem(canopyFasciaCornerSwId, JRMBlocks.canopyFasciaCornerSw, JRMItems.canopyFasciaCornerSw);

        ResourceLocation canopyFasciaCornerNwId = resourceId("canopy_fascia_corner_nw");
        registerBlockWithItem(canopyFasciaCornerNwId, JRMBlocks.canopyFasciaCornerNw, JRMItems.canopyFasciaCornerNw);

        ResourceLocation canopyFasciaCornerSeId = resourceId("canopy_fascia_corner_se");
        registerBlockWithItem(canopyFasciaCornerSeId, JRMBlocks.canopyFasciaCornerSe, JRMItems.canopyFasciaCornerSe);

        ResourceLocation canopyFasciaCornerNeId = resourceId("canopy_fascia_corner_ne");
        registerBlockWithItem(canopyFasciaCornerNeId, JRMBlocks.canopyFasciaCornerNe, JRMItems.canopyFasciaCornerNe);

        ResourceLocation canopyFasciaTeeNorthTallId = resourceId("canopy_fascia_tee_north_tall");
        registerBlockWithItem(canopyFasciaTeeNorthTallId, JRMBlocks.canopyFasciaTeeNorthTall, JRMItems.canopyFasciaTeeNorthTall);

        ResourceLocation canopyFasciaTeeSouthTallId = resourceId("canopy_fascia_tee_south_tall");
        registerBlockWithItem(canopyFasciaTeeSouthTallId, JRMBlocks.canopyFasciaTeeSouthTall, JRMItems.canopyFasciaTeeSouthTall);

        ResourceLocation canopyFasciaTeeSouthShortId = resourceId("canopy_fascia_tee_south_short");
        registerBlockWithItem(canopyFasciaTeeSouthShortId, JRMBlocks.canopyFasciaTeeSouthShort, JRMItems.canopyFasciaTeeSouthShort);

        ResourceLocation canopyFasciaTeeNorthShortId = resourceId("canopy_fascia_tee_north_short");
        registerBlockWithItem(canopyFasciaTeeNorthShortId, JRMBlocks.canopyFasciaTeeNorthShort, JRMItems.canopyFasciaTeeNorthShort);

        ResourceLocation canopyFasciaCrossId = resourceId("canopy_fascia_cross");
        registerBlockWithItem(canopyFasciaCrossId, JRMBlocks.canopyFasciaCross, JRMItems.canopyFasciaCross);

        ResourceLocation stationFenceId = resourceId("station_fence");
        registerBlockWithItem(stationFenceId, JRMBlocks.stationFence, JRMItems.stationFence);

        ResourceLocation stationFenceCornerId = resourceId("station_fence_corner");
        registerBlockWithItem(stationFenceCornerId, JRMBlocks.stationFenceCorner, JRMItems.stationFenceCorner);

        ResourceLocation bench1Id = resourceId("bench_1");
        registerBlockWithItem(bench1Id, JRMBlocks.bench1, JRMItems.bench1);

        ResourceLocation bench2Id = resourceId("bench_2");
        registerBlockWithItem(bench2Id, JRMBlocks.bench2, JRMItems.bench2);

        ResourceLocation bench3Id = resourceId("bench_3");
        registerBlockWithItem(bench3Id, JRMBlocks.bench3, JRMItems.bench3);

        ResourceLocation platformBlock1Id = resourceId("platform_block_1");
        registerBlockWithItem(platformBlock1Id, JRMBlocks.platformBlock1, JRMItems.platformBlock1);

        ResourceLocation platformBlock2Id = resourceId("platform_block_2");
        registerBlockWithItem(platformBlock2Id, JRMBlocks.platformBlock2, JRMItems.platformBlock2);

        ResourceLocation platformBlock3Id = resourceId("platform_block_3");
        registerBlockWithItem(platformBlock3Id, JRMBlocks.platformBlock3, JRMItems.platformBlock3);

        ResourceLocation platformBlock4Id = resourceId("platform_block_4");
        registerBlockWithItem(platformBlock4Id, JRMBlocks.platformBlock4, JRMItems.platformBlock4);

        ResourceLocation concrete1Id = resourceId("concrete_1");
        registerBlockWithItem(concrete1Id, JRMBlocks.concrete1, JRMItems.concrete1);

        ResourceLocation concrete2Id = resourceId("concrete_2");
        registerBlockWithItem(concrete2Id, JRMBlocks.concrete2, JRMItems.concrete2);

        ResourceLocation concrete3Id = resourceId("concrete_3");
        registerBlockWithItem(concrete3Id, JRMBlocks.concrete3, JRMItems.concrete3);

        ResourceLocation concreteBottomId = resourceId("concrete_bottom");
        registerBlockWithItem(concreteBottomId, JRMBlocks.concreteBottom, JRMItems.concreteBottom);

        ResourceLocation interiorCeilingId = resourceId("interior_ceiling");
        registerBlockWithItem(interiorCeilingId, JRMBlocks.interiorCeiling, JRMItems.interiorCeiling);

        ResourceLocation interiorCeilingRoofId = resourceId("interior_ceiling_roof");
        registerBlockWithItem(interiorCeilingRoofId, JRMBlocks.interiorCeilingRoof, JRMItems.interiorCeilingRoof);

        ResourceLocation stationCeilingId = resourceId("station_ceiling");
        registerBlockWithItem(stationCeilingId, JRMBlocks.stationCeiling, JRMItems.stationCeiling);

        Registry.register(BuiltInRegistries.ITEM, resourceId("train"), JRMItems.train);
        Registry.register(BuiltInRegistries.ITEM, resourceId("wrench"), JRMItems.wrench);
        Registry.register(BuiltInRegistries.ITEM, resourceId("railway_manager"), JRMItems.scenarioEditor);
        Registry.register(BuiltInRegistries.ITEM, resourceId("catenary_wire"), JRMItems.catenaryWire);
        Registry.register(BuiltInRegistries.ITEM, resourceId("auxiliary_wire"), JRMItems.auxiliaryWire);

        BlockEntityType<RailNodeBlockEntity> railNodeType = BlockEntityType.Builder.of(RailNodeBlockEntity::new, JRMBlocks.railNode).build(null);
        JRMBlockEntities.setRailNode(railNodeType);
        Registry.register(BuiltInRegistries.BLOCK_ENTITY_TYPE, railId, railNodeType);

        BlockEntityType<DirectionalSpeedLimitSignBlockEntity> directionalSpeedLimitType = BlockEntityType.Builder.of(DirectionalSpeedLimitSignBlockEntity::new, JRMBlocks.directionalSpeedLimitSign).build(null);
        JRMBlockEntities.setDirectionalSpeedLimitSign(directionalSpeedLimitType);
        Registry.register(BuiltInRegistries.BLOCK_ENTITY_TYPE, directionalSpeedLimitId, directionalSpeedLimitType);

        BlockEntityType<ObjModelBlockEntity> objModelType = BlockEntityType.Builder.of(ObjModelBlockEntity::new, JRMBlocks.getObjBlocks().toArray(new Block[0])).build(null);
        JRMBlockEntities.setObjModel(objModelType);
        Registry.register(BuiltInRegistries.BLOCK_ENTITY_TYPE, resourceId("obj_model"), objModelType);

        MenuType<SpeedLimitSignMenu> speedLimitMenu = new MenuType<>(SpeedLimitSignMenu::new, FeatureFlags.VANILLA_SET);
        JRMMenus.setSpeedLimitSign(speedLimitMenu);
        Registry.register(BuiltInRegistries.MENU, resourceId("speed_limit_sign"), speedLimitMenu);

        MenuType<StationSignOverlayMenu> stationSignOverlayMenu = new MenuType<>(StationSignOverlayMenu::new, FeatureFlags.VANILLA_SET);
        JRMMenus.setStationSignOverlay(stationSignOverlayMenu);
        Registry.register(BuiltInRegistries.MENU, resourceId("station_sign_overlay"), stationSignOverlayMenu);

        MenuType<RailwaySignOverlayMenu> railwaySignOverlayMenu = new MenuType<>(RailwaySignOverlayMenu::new, FeatureFlags.VANILLA_SET);
        JRMMenus.setRailwaySignOverlay(railwaySignOverlayMenu);
        Registry.register(BuiltInRegistries.MENU, resourceId("railway_sign_overlay"), railwaySignOverlayMenu);

        MenuType<RailwayPidsMenu> railwayPidsMenu = new MenuType<>(RailwayPidsMenu::new, FeatureFlags.VANILLA_SET);
        JRMMenus.setRailwayPids(railwayPidsMenu);
        Registry.register(BuiltInRegistries.MENU, resourceId("railway_pids"), railwayPidsMenu);

        EntityType<TrainEntity> trainType = EntityType.Builder.of(TrainEntity::new, MobCategory.MISC)
                .sized(1.4f, 1.1f)
                .clientTrackingRange(64)
                .updateInterval(1)
                .build(null);
        JRMEntities.setTrain(trainType);
        Registry.register(BuiltInRegistries.ENTITY_TYPE, resourceId("train"), trainType);

        EntityType<TrainBogieEntity> bogieType = EntityType.Builder.of(TrainBogieEntity::new, MobCategory.MISC)
                .sized(0.9f, 0.6f)
                .clientTrackingRange(64)
                .updateInterval(1)
                .build(null);
        JRMEntities.setTrainBogie(bogieType);
        Registry.register(BuiltInRegistries.ENTITY_TYPE, resourceId("train_bogie"), bogieType);

        EntityType<TrainSeatEntity> seatType = EntityType.Builder.of(TrainSeatEntity::new, MobCategory.MISC)
                .sized(0.6f, 0.9f)
                .clientTrackingRange(64)
                .updateInterval(1)
                .build(null);
        JRMEntities.setTrainSeat(seatType);
        Registry.register(BuiltInRegistries.ENTITY_TYPE, resourceId("train_seat"), seatType);

        EntityType<TrainDriverEntity> driverType = EntityType.Builder.of(TrainDriverEntity::new, MobCategory.MISC)
                .sized(0.6f, 1.8f)
                .clientTrackingRange(64)
                .updateInterval(1)
                .build(null);
        JRMEntities.setTrainDriver(driverType);
        Registry.register(BuiltInRegistries.ENTITY_TYPE, resourceId("train_driver"), driverType);
        FabricDefaultAttributeRegistry.register(driverType, TrainDriverEntity.createAttributes());

        CreativeModeTab railwayTab = FabricItemGroup.builder()
                .title(Component.translatable("itemGroup.jrm.railway"))
                .icon(() -> new ItemStack(JRMItems.train))
                .displayItems((params, output) -> {
                    output.accept(JRMItems.railNode);
                    output.accept(JRMItems.train);
                    output.accept(JRMItems.wrench);
                    output.accept(JRMItems.scenarioEditor);
                    output.accept(JRMItems.catenaryWire);
                    output.accept(JRMItems.auxiliaryWire);
                    output.accept(JRMItems.directionalSpeedLimitSign);
                    output.accept(JRMItems.signalLed1);
                    output.accept(JRMItems.signalLed2);
                    output.accept(JRMItems.railroadCrossing);
                    output.accept(JRMItems.atsSBeacon);
                    output.accept(JRMItems.atsPBeacon);
                    output.accept(JRMItems.atsPStopBeacon);
                    output.accept(JRMItems.sign1);
                    output.accept(JRMItems.stationSignTop);
                    output.accept(JRMItems.stationSignEntrance);
                    output.accept(JRMItems.railwaySign);
                    output.accept(JRMItems.railwayPids1980);
                    output.accept(JRMItems.lcdRailwayPids);
                    output.accept(JRMItems.stationFence);
                    output.accept(JRMItems.stationFenceCorner);
                    output.accept(JRMItems.bench1);
                    output.accept(JRMItems.bench2);
                    output.accept(JRMItems.bench3);
                })
                .build();

        CreativeModeTab buildingTab = FabricItemGroup.builder()
                .title(Component.translatable("itemGroup.jrm.building"))
                .icon(() -> new ItemStack(JRMItems.platformBlock1))
                .displayItems((params, output) -> {
                    output.accept(JRMItems.canopyPole);
                    output.accept(JRMItems.canopyPoleFascia);
                    output.accept(JRMItems.canopyPoleFasciaTeeSouth);
                    output.accept(JRMItems.canopyPoleFasciaCross);
                    output.accept(JRMItems.canopyRoof);
                    output.accept(JRMItems.canopySoffitTall);
                    output.accept(JRMItems.canopySoffitShort);
                    output.accept(JRMItems.canopyFascia);
                    output.accept(JRMItems.canopyFasciaCornerSw);
                    output.accept(JRMItems.canopyFasciaCornerNw);
                    output.accept(JRMItems.canopyFasciaCornerSe);
                    output.accept(JRMItems.canopyFasciaCornerNe);
                    output.accept(JRMItems.canopyFasciaTeeNorthTall);
                    output.accept(JRMItems.canopyFasciaTeeSouthTall);
                    output.accept(JRMItems.canopyFasciaTeeSouthShort);
                    output.accept(JRMItems.canopyFasciaTeeNorthShort);
                    output.accept(JRMItems.canopyFasciaCross);
                    output.accept(JRMItems.fluorescentLightCeiling);
                    output.accept(JRMItems.platformBlock1);
                    output.accept(JRMItems.platformBlock2);
                    output.accept(JRMItems.platformBlock3);
                    output.accept(JRMItems.platformBlock4);
                    output.accept(JRMItems.concrete1);
                    output.accept(JRMItems.concrete2);
                    output.accept(JRMItems.concrete3);
                    output.accept(JRMItems.concreteBottom);
                    output.accept(JRMItems.interiorCeiling);
                    output.accept(JRMItems.interiorCeilingRoof);
                    output.accept(JRMItems.stationCeiling);
                })
                .build();

        Registry.register(BuiltInRegistries.CREATIVE_MODE_TAB, railwayTabId, railwayTab);
        Registry.register(BuiltInRegistries.CREATIVE_MODE_TAB, buildingTabId, buildingTab);
    }

    private static void registerBlockWithItem(ResourceLocation resourceId, Block block, Item item) {
        Registry.register(BuiltInRegistries.BLOCK, resourceId, block);
        Registry.register(BuiltInRegistries.ITEM, resourceId, item);
    }

    private static ResourceLocation resourceId(String path) {
        return ResourceLocation.fromNamespaceAndPath(Constants.MOD_ID, path);
    }
}
