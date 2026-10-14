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
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.flag.FeatureFlags;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.inventory.MenuType;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

public class JRMNeoForgeRegistries {
    private static final DeferredRegister<Block> blocks = DeferredRegister.create(Registries.BLOCK, Constants.MOD_ID);
    private static final DeferredRegister<Item> items = DeferredRegister.create(Registries.ITEM, Constants.MOD_ID);
    private static final DeferredRegister<BlockEntityType<?>> blockEntities = DeferredRegister.create(Registries.BLOCK_ENTITY_TYPE, Constants.MOD_ID);
    private static final DeferredRegister<EntityType<?>> entities = DeferredRegister.create(Registries.ENTITY_TYPE, Constants.MOD_ID);
    private static final DeferredRegister<MenuType<?>> menus = DeferredRegister.create(Registries.MENU, Constants.MOD_ID);
    private static final DeferredRegister<CreativeModeTab> tabs = DeferredRegister.create(Registries.CREATIVE_MODE_TAB, Constants.MOD_ID);

    private static final DeferredHolder<Block, Block> railNodeBlock = blocks.register("rail_node", () -> JRMBlocks.railNode);
    private static final DeferredHolder<Item, Item> railNodeItem = items.register("rail_node", () -> JRMItems.railNode);
    private static final DeferredHolder<Block, Block> directionalSpeedLimitSignBlock = blocks.register("speed_limit_sign_directional", () -> JRMBlocks.directionalSpeedLimitSign);
    private static final DeferredHolder<Item, Item> directionalSpeedLimitSignItem = items.register("speed_limit_sign_directional", () -> JRMItems.directionalSpeedLimitSign);
    private static final DeferredHolder<Block, Block> signalLed1Block = blocks.register("signal_led_1", () -> JRMBlocks.signalLed1);
    private static final DeferredHolder<Item, Item> signalLed1Item = items.register("signal_led_1", () -> JRMItems.signalLed1);
    private static final DeferredHolder<Block, Block> signalLed2Block = blocks.register("signal_led_2", () -> JRMBlocks.signalLed2);
    private static final DeferredHolder<Item, Item> signalLed2Item = items.register("signal_led_2", () -> JRMItems.signalLed2);
    private static final DeferredHolder<Block, Block> railroadCrossingBlock = blocks.register("railroad_crossing", () -> JRMBlocks.railroadCrossing);
    private static final DeferredHolder<Item, Item> railroadCrossingItem = items.register("railroad_crossing", () -> JRMItems.railroadCrossing);
    private static final DeferredHolder<Block, Block> atsSBeaconBlock = blocks.register("ats_s", () -> JRMBlocks.atsSBeacon);
    private static final DeferredHolder<Item, Item> atsSBeaconItem = items.register("ats_s", () -> JRMItems.atsSBeacon);
    private static final DeferredHolder<Block, Block> atsPBeaconBlock = blocks.register("ats_p", () -> JRMBlocks.atsPBeacon);
    private static final DeferredHolder<Item, Item> atsPBeaconItem = items.register("ats_p", () -> JRMItems.atsPBeacon);
    private static final DeferredHolder<Block, Block> atsPStopBeaconBlock = blocks.register("ats_p_stop", () -> JRMBlocks.atsPStopBeacon);
    private static final DeferredHolder<Item, Item> atsPStopBeaconItem = items.register("ats_p_stop", () -> JRMItems.atsPStopBeacon);
    private static final DeferredHolder<Block, Block> sign1Block = blocks.register("sign_1", () -> JRMBlocks.sign1);
    private static final DeferredHolder<Item, Item> sign1Item = items.register("sign_1", () -> JRMItems.sign1);
    private static final DeferredHolder<Block, Block> stationSignTopBlock = blocks.register("station_sign_top", () -> JRMBlocks.stationSignTop);
    private static final DeferredHolder<Item, Item> stationSignTopItem = items.register("station_sign_top", () -> JRMItems.stationSignTop);
    private static final DeferredHolder<Block, Block> stationSignEntranceBlock = blocks.register("station_sign_entrance", () -> JRMBlocks.stationSignEntrance);
    private static final DeferredHolder<Item, Item> stationSignEntranceItem = items.register("station_sign_entrance", () -> JRMItems.stationSignEntrance);
    private static final DeferredHolder<Block, Block> fluorescentLightCeilingBlock = blocks.register("fluorescent_light_ceiling", () -> JRMBlocks.fluorescentLightCeiling);
    private static final DeferredHolder<Item, Item> fluorescentLightCeilingItem = items.register("fluorescent_light_ceiling", () -> JRMItems.fluorescentLightCeiling);
    private static final DeferredHolder<Block, Block> railwaySignBlock = blocks.register("railway_sign", () -> JRMBlocks.railwaySign);
    private static final DeferredHolder<Item, Item> railwaySignItem = items.register("railway_sign", () -> JRMItems.railwaySign);
    private static final DeferredHolder<Block, Block> railwayPids1980Block = blocks.register("railway_pids_1980", () -> JRMBlocks.railwayPids1980);
    private static final DeferredHolder<Item, Item> railwayPids1980Item = items.register("railway_pids_1980", () -> JRMItems.railwayPids1980);
    private static final DeferredHolder<Block, Block> lcdRailwayPidsBlock = blocks.register("lcd_railway_pids", () -> JRMBlocks.lcdRailwayPids);
    private static final DeferredHolder<Item, Item> lcdRailwayPidsItem = items.register("lcd_railway_pids", () -> JRMItems.lcdRailwayPids);
    private static final DeferredHolder<Block, Block> canopyPoleBlock = blocks.register("canopy_pole", () -> JRMBlocks.canopyPole);
    private static final DeferredHolder<Item, Item> canopyPoleItem = items.register("canopy_pole", () -> JRMItems.canopyPole);
    private static final DeferredHolder<Block, Block> canopyPoleFasciaBlock = blocks.register("canopy_pole_fascia", () -> JRMBlocks.canopyPoleFascia);
    private static final DeferredHolder<Item, Item> canopyPoleFasciaItem = items.register("canopy_pole_fascia", () -> JRMItems.canopyPoleFascia);
    private static final DeferredHolder<Block, Block> canopyPoleFasciaTeeSouthBlock = blocks.register("canopy_pole_fascia_tee_south", () -> JRMBlocks.canopyPoleFasciaTeeSouth);
    private static final DeferredHolder<Item, Item> canopyPoleFasciaTeeSouthItem = items.register("canopy_pole_fascia_tee_south", () -> JRMItems.canopyPoleFasciaTeeSouth);
    private static final DeferredHolder<Block, Block> canopyPoleFasciaCrossBlock = blocks.register("canopy_pole_fascia_cross", () -> JRMBlocks.canopyPoleFasciaCross);
    private static final DeferredHolder<Item, Item> canopyPoleFasciaCrossItem = items.register("canopy_pole_fascia_cross", () -> JRMItems.canopyPoleFasciaCross);
    private static final DeferredHolder<Block, Block> canopyRoofBlock = blocks.register("canopy_roof", () -> JRMBlocks.canopyRoof);
    private static final DeferredHolder<Item, Item> canopyRoofItem = items.register("canopy_roof", () -> JRMItems.canopyRoof);
    private static final DeferredHolder<Block, Block> canopySoffitTallBlock = blocks.register("canopy_soffit_tall", () -> JRMBlocks.canopySoffitTall);
    private static final DeferredHolder<Item, Item> canopySoffitTallItem = items.register("canopy_soffit_tall", () -> JRMItems.canopySoffitTall);
    private static final DeferredHolder<Block, Block> canopySoffitShortBlock = blocks.register("canopy_soffit_short", () -> JRMBlocks.canopySoffitShort);
    private static final DeferredHolder<Item, Item> canopySoffitShortItem = items.register("canopy_soffit_short", () -> JRMItems.canopySoffitShort);
    private static final DeferredHolder<Block, Block> canopyFasciaBlock = blocks.register("canopy_fascia", () -> JRMBlocks.canopyFascia);
    private static final DeferredHolder<Item, Item> canopyFasciaItem = items.register("canopy_fascia", () -> JRMItems.canopyFascia);
    private static final DeferredHolder<Block, Block> canopyFasciaCornerSwBlock = blocks.register("canopy_fascia_corner_sw", () -> JRMBlocks.canopyFasciaCornerSw);
    private static final DeferredHolder<Item, Item> canopyFasciaCornerSwItem = items.register("canopy_fascia_corner_sw", () -> JRMItems.canopyFasciaCornerSw);
    private static final DeferredHolder<Block, Block> canopyFasciaCornerNwBlock = blocks.register("canopy_fascia_corner_nw", () -> JRMBlocks.canopyFasciaCornerNw);
    private static final DeferredHolder<Item, Item> canopyFasciaCornerNwItem = items.register("canopy_fascia_corner_nw", () -> JRMItems.canopyFasciaCornerNw);
    private static final DeferredHolder<Block, Block> canopyFasciaCornerSeBlock = blocks.register("canopy_fascia_corner_se", () -> JRMBlocks.canopyFasciaCornerSe);
    private static final DeferredHolder<Item, Item> canopyFasciaCornerSeItem = items.register("canopy_fascia_corner_se", () -> JRMItems.canopyFasciaCornerSe);
    private static final DeferredHolder<Block, Block> canopyFasciaCornerNeBlock = blocks.register("canopy_fascia_corner_ne", () -> JRMBlocks.canopyFasciaCornerNe);
    private static final DeferredHolder<Item, Item> canopyFasciaCornerNeItem = items.register("canopy_fascia_corner_ne", () -> JRMItems.canopyFasciaCornerNe);
    private static final DeferredHolder<Block, Block> canopyFasciaTeeNorthTallBlock = blocks.register("canopy_fascia_tee_north_tall", () -> JRMBlocks.canopyFasciaTeeNorthTall);
    private static final DeferredHolder<Item, Item> canopyFasciaTeeNorthTallItem = items.register("canopy_fascia_tee_north_tall", () -> JRMItems.canopyFasciaTeeNorthTall);
    private static final DeferredHolder<Block, Block> canopyFasciaTeeSouthTallBlock = blocks.register("canopy_fascia_tee_south_tall", () -> JRMBlocks.canopyFasciaTeeSouthTall);
    private static final DeferredHolder<Item, Item> canopyFasciaTeeSouthTallItem = items.register("canopy_fascia_tee_south_tall", () -> JRMItems.canopyFasciaTeeSouthTall);
    private static final DeferredHolder<Block, Block> canopyFasciaTeeSouthShortBlock = blocks.register("canopy_fascia_tee_south_short", () -> JRMBlocks.canopyFasciaTeeSouthShort);
    private static final DeferredHolder<Item, Item> canopyFasciaTeeSouthShortItem = items.register("canopy_fascia_tee_south_short", () -> JRMItems.canopyFasciaTeeSouthShort);
    private static final DeferredHolder<Block, Block> canopyFasciaTeeNorthShortBlock = blocks.register("canopy_fascia_tee_north_short", () -> JRMBlocks.canopyFasciaTeeNorthShort);
    private static final DeferredHolder<Item, Item> canopyFasciaTeeNorthShortItem = items.register("canopy_fascia_tee_north_short", () -> JRMItems.canopyFasciaTeeNorthShort);
    private static final DeferredHolder<Block, Block> canopyFasciaCrossBlock = blocks.register("canopy_fascia_cross", () -> JRMBlocks.canopyFasciaCross);
    private static final DeferredHolder<Item, Item> canopyFasciaCrossItem = items.register("canopy_fascia_cross", () -> JRMItems.canopyFasciaCross);
    private static final DeferredHolder<Block, Block> stationFenceBlock = blocks.register("station_fence", () -> JRMBlocks.stationFence);
    private static final DeferredHolder<Item, Item> stationFenceItem = items.register("station_fence", () -> JRMItems.stationFence);
    private static final DeferredHolder<Block, Block> stationFenceCornerBlock = blocks.register("station_fence_corner", () -> JRMBlocks.stationFenceCorner);
    private static final DeferredHolder<Item, Item> stationFenceCornerItem = items.register("station_fence_corner", () -> JRMItems.stationFenceCorner);
    private static final DeferredHolder<Block, Block> bench1Block = blocks.register("bench_1", () -> JRMBlocks.bench1);
    private static final DeferredHolder<Item, Item> bench1Item = items.register("bench_1", () -> JRMItems.bench1);
    private static final DeferredHolder<Block, Block> bench2Block = blocks.register("bench_2", () -> JRMBlocks.bench2);
    private static final DeferredHolder<Item, Item> bench2Item = items.register("bench_2", () -> JRMItems.bench2);
    private static final DeferredHolder<Block, Block> bench3Block = blocks.register("bench_3", () -> JRMBlocks.bench3);
    private static final DeferredHolder<Item, Item> bench3Item = items.register("bench_3", () -> JRMItems.bench3);
    private static final DeferredHolder<Block, Block> platformBlock1Block = blocks.register("platform_block_1", () -> JRMBlocks.platformBlock1);
    private static final DeferredHolder<Item, Item> platformBlock1Item = items.register("platform_block_1", () -> JRMItems.platformBlock1);
    private static final DeferredHolder<Block, Block> platformBlock2Block = blocks.register("platform_block_2", () -> JRMBlocks.platformBlock2);
    private static final DeferredHolder<Item, Item> platformBlock2Item = items.register("platform_block_2", () -> JRMItems.platformBlock2);
    private static final DeferredHolder<Block, Block> platformBlock3Block = blocks.register("platform_block_3", () -> JRMBlocks.platformBlock3);
    private static final DeferredHolder<Item, Item> platformBlock3Item = items.register("platform_block_3", () -> JRMItems.platformBlock3);
    private static final DeferredHolder<Block, Block> platformBlock4Block = blocks.register("platform_block_4", () -> JRMBlocks.platformBlock4);
    private static final DeferredHolder<Item, Item> platformBlock4Item = items.register("platform_block_4", () -> JRMItems.platformBlock4);
    private static final DeferredHolder<Block, Block> concrete1Block = blocks.register("concrete_1", () -> JRMBlocks.concrete1);
    private static final DeferredHolder<Item, Item> concrete1Item = items.register("concrete_1", () -> JRMItems.concrete1);
    private static final DeferredHolder<Block, Block> concrete2Block = blocks.register("concrete_2", () -> JRMBlocks.concrete2);
    private static final DeferredHolder<Item, Item> concrete2Item = items.register("concrete_2", () -> JRMItems.concrete2);
    private static final DeferredHolder<Block, Block> concrete3Block = blocks.register("concrete_3", () -> JRMBlocks.concrete3);
    private static final DeferredHolder<Item, Item> concrete3Item = items.register("concrete_3", () -> JRMItems.concrete3);
    private static final DeferredHolder<Block, Block> concreteBottomBlock = blocks.register("concrete_bottom", () -> JRMBlocks.concreteBottom);
    private static final DeferredHolder<Item, Item> concreteBottomItem = items.register("concrete_bottom", () -> JRMItems.concreteBottom);
    private static final DeferredHolder<Block, Block> interiorCeilingBlock = blocks.register("interior_ceiling", () -> JRMBlocks.interiorCeiling);
    private static final DeferredHolder<Item, Item> interiorCeilingItem = items.register("interior_ceiling", () -> JRMItems.interiorCeiling);
    private static final DeferredHolder<Block, Block> interiorCeilingRoofBlock = blocks.register("interior_ceiling_roof", () -> JRMBlocks.interiorCeilingRoof);
    private static final DeferredHolder<Item, Item> interiorCeilingRoofItem = items.register("interior_ceiling_roof", () -> JRMItems.interiorCeilingRoof);
    private static final DeferredHolder<Block, Block> stationCeilingBlock = blocks.register("station_ceiling", () -> JRMBlocks.stationCeiling);
    private static final DeferredHolder<Item, Item> stationCeilingItem = items.register("station_ceiling", () -> JRMItems.stationCeiling);
    private static final DeferredHolder<Item, Item> trainItem = items.register("train", () -> JRMItems.train);
    private static final DeferredHolder<Item, Item> wrenchItem = items.register("wrench", () -> JRMItems.wrench);
    private static final DeferredHolder<Item, Item> scenarioEditorItem = items.register("railway_manager", () -> JRMItems.scenarioEditor);
    private static final DeferredHolder<Item, Item> catenaryWireItem = items.register("catenary_wire", () -> JRMItems.catenaryWire);
    private static final DeferredHolder<Item, Item> auxiliaryWireItem = items.register("auxiliary_wire", () -> JRMItems.auxiliaryWire);

    private static final DeferredHolder<BlockEntityType<?>, BlockEntityType<RailNodeBlockEntity>> railNodeEntity =
            blockEntities.register("rail_node", () -> {
                BlockEntityType<RailNodeBlockEntity> type = BlockEntityType.Builder.of(RailNodeBlockEntity::new, JRMBlocks.railNode).build(null);
                JRMBlockEntities.setRailNode(type);
                return type;
            });
    private static final DeferredHolder<BlockEntityType<?>, BlockEntityType<DirectionalSpeedLimitSignBlockEntity>>
            directionalSpeedLimitSignEntity =
            blockEntities.register("speed_limit_sign_directional", () -> {
                BlockEntityType<DirectionalSpeedLimitSignBlockEntity> type = BlockEntityType.Builder.of(DirectionalSpeedLimitSignBlockEntity::new, JRMBlocks.directionalSpeedLimitSign).build(null);
                JRMBlockEntities.setDirectionalSpeedLimitSign(type);
                return type;
            });
    private static final DeferredHolder<BlockEntityType<?>, BlockEntityType<ObjModelBlockEntity>>
            objModelEntity =
            blockEntities.register("obj_model", () -> {
                BlockEntityType<ObjModelBlockEntity> type = BlockEntityType.Builder.of(ObjModelBlockEntity::new, JRMBlocks.getObjBlocks().toArray(new Block[0])).build(null);
                JRMBlockEntities.setObjModel(type);
                return type;
            });

    private static final DeferredHolder<MenuType<?>, MenuType<SpeedLimitSignMenu>> speedLimitSignMenu =
            menus.register("speed_limit_sign", () -> {
                MenuType<SpeedLimitSignMenu> type = new MenuType<>(SpeedLimitSignMenu::new, FeatureFlags.VANILLA_SET);
                JRMMenus.setSpeedLimitSign(type);
                return type;
            });
    private static final DeferredHolder<MenuType<?>, MenuType<StationSignOverlayMenu>> stationSignOverlayMenu =
            menus.register("station_sign_overlay", () -> {
                MenuType<StationSignOverlayMenu> type = new MenuType<>(StationSignOverlayMenu::new, FeatureFlags.VANILLA_SET);
                JRMMenus.setStationSignOverlay(type);
                return type;
            });
    private static final DeferredHolder<MenuType<?>, MenuType<RailwaySignOverlayMenu>> railwaySignOverlayMenu =
            menus.register("railway_sign_overlay", () -> {
                MenuType<RailwaySignOverlayMenu> type = new MenuType<>(RailwaySignOverlayMenu::new, FeatureFlags.VANILLA_SET);
                JRMMenus.setRailwaySignOverlay(type);
                return type;
            });
    private static final DeferredHolder<MenuType<?>, MenuType<RailwayPidsMenu>> railwayPidsMenu =
            menus.register("railway_pids", () -> {
                MenuType<RailwayPidsMenu> type = new MenuType<>(RailwayPidsMenu::new, FeatureFlags.VANILLA_SET);
                JRMMenus.setRailwayPids(type);
                return type;
            });

    private static final DeferredHolder<EntityType<?>, EntityType<TrainEntity>> trainEntity =
            entities.register("train", () -> {
                EntityType<TrainEntity> type = EntityType.Builder.of(TrainEntity::new, MobCategory.MISC)
                        .sized(1.4f, 1.1f)
                        .clientTrackingRange(64)
                        .updateInterval(1)
                        .build(null);
                JRMEntities.setTrain(type);
                return type;
            });

    private static final DeferredHolder<EntityType<?>, EntityType<TrainBogieEntity>> bogieEntity =
            entities.register("train_bogie", () -> {
                EntityType<TrainBogieEntity> type = EntityType.Builder.of(TrainBogieEntity::new, MobCategory.MISC)
                        .sized(0.9f, 0.6f)
                        .clientTrackingRange(64)
                        .updateInterval(1)
                        .build(null);
                JRMEntities.setTrainBogie(type);
                return type;
            });

    private static final DeferredHolder<EntityType<?>, EntityType<TrainSeatEntity>> seatEntity =
            entities.register("train_seat", () -> {
                EntityType<TrainSeatEntity> type = EntityType.Builder.of(TrainSeatEntity::new, MobCategory.MISC)
                        .sized(0.6f, 0.9f)
                        .clientTrackingRange(64)
                        .updateInterval(1)
                        .build(null);
                JRMEntities.setTrainSeat(type);
                return type;
            });

    private static final DeferredHolder<EntityType<?>, EntityType<TrainDriverEntity>> driverEntity =
            entities.register("train_driver", () -> {
                EntityType<TrainDriverEntity> type = EntityType.Builder.of(TrainDriverEntity::new, MobCategory.MISC)
                        .sized(0.6f, 1.8f)
                        .clientTrackingRange(64)
                        .updateInterval(1)
                        .build(null);
                JRMEntities.setTrainDriver(type);
                return type;
            });

    private static final DeferredHolder<CreativeModeTab, CreativeModeTab> railwayTab =
            tabs.register("railway", () -> CreativeModeTab.builder()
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
                    .build());

    private static final DeferredHolder<CreativeModeTab, CreativeModeTab> buildingTab =
            tabs.register("building", () -> CreativeModeTab.builder()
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
                    .build());

    public static void init(IEventBus bus) {
        blocks.register(bus);
        items.register(bus);
        blockEntities.register(bus);
        entities.register(bus);
        menus.register(bus);
        tabs.register(bus);
    }

    private static ResourceLocation resourceId(String path) {
        return ResourceLocation.fromNamespaceAndPath(Constants.MOD_ID, path);
    }
}
