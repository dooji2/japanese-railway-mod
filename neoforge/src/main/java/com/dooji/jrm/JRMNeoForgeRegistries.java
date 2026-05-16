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
    private static final DeferredHolder<Block, Block> sign1Block = blocks.register("sign_1", () -> JRMBlocks.sign1);
    private static final DeferredHolder<Item, Item> sign1Item = items.register("sign_1", () -> JRMItems.sign1);
    private static final DeferredHolder<Block, Block> railwaySignBlock = blocks.register("railway_sign", () -> JRMBlocks.railwaySign);
    private static final DeferredHolder<Item, Item> railwaySignItem = items.register("railway_sign", () -> JRMItems.railwaySign);
    private static final DeferredHolder<Block, Block> railwayPids1980Block = blocks.register("railway_pids_1980", () -> JRMBlocks.railwayPids1980);
    private static final DeferredHolder<Item, Item> railwayPids1980Item = items.register("railway_pids_1980", () -> JRMItems.railwayPids1980);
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
    private static final DeferredHolder<Item, Item> trainItem = items.register("train", () -> JRMItems.train);
    private static final DeferredHolder<Item, Item> wrenchItem = items.register("wrench", () -> JRMItems.wrench);
    private static final DeferredHolder<Item, Item> scenarioEditorItem = items.register("scenario_editor", () -> JRMItems.scenarioEditor);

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

    private static final DeferredHolder<CreativeModeTab, CreativeModeTab> mainTab =
            tabs.register("main", () -> CreativeModeTab.builder()
                    .title(Component.translatable("itemGroup.jrm"))
                    .icon(() -> new ItemStack(JRMItems.train))
                    .displayItems((params, output) -> {
                        output.accept(JRMItems.railNode);
                        output.accept(JRMItems.directionalSpeedLimitSign);
                        output.accept(JRMItems.signalLed1);
                        output.accept(JRMItems.signalLed2);
                        output.accept(JRMItems.railroadCrossing);
                        output.accept(JRMItems.atsSBeacon);
                        output.accept(JRMItems.sign1);
                        output.accept(JRMItems.railwaySign);
                        output.accept(JRMItems.railwayPids1980);
                        output.accept(JRMItems.platformBlock1);
                        output.accept(JRMItems.platformBlock2);
                        output.accept(JRMItems.platformBlock3);
                        output.accept(JRMItems.platformBlock4);
                        output.accept(JRMItems.concrete1);
                        output.accept(JRMItems.concrete2);
                        output.accept(JRMItems.train);
                        output.accept(JRMItems.wrench);
                        output.accept(JRMItems.scenarioEditor);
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
