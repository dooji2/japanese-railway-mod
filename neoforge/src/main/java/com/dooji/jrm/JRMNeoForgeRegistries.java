package com.dooji.jrm;

import com.dooji.jrm.entity.TrainBogieEntity;
import com.dooji.jrm.entity.TrainEntity;
import com.dooji.jrm.entity.TrainSeatEntity;
import com.dooji.jrm.obj.ObjModelBlockEntity;
import com.dooji.jrm.rail.RailNodeBlockEntity;
import com.dooji.jrm.rail.block.DirectionalSpeedLimitSignBlockEntity;
import com.dooji.jrm.rail.block.SpeedLimitSignBlockEntity;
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
    private static final DeferredHolder<Block, Block> speedLimitSignBlock = blocks.register("speed_limit_sign", () -> JRMBlocks.speedLimitSign);
    private static final DeferredHolder<Item, Item> speedLimitSignItem = items.register("speed_limit_sign", () -> JRMItems.speedLimitSign);
    private static final DeferredHolder<Block, Block> directionalSpeedLimitSignBlock = blocks.register("speed_limit_sign_directional", () -> JRMBlocks.directionalSpeedLimitSign);
    private static final DeferredHolder<Item, Item> directionalSpeedLimitSignItem = items.register("speed_limit_sign_directional", () -> JRMItems.directionalSpeedLimitSign);
    private static final DeferredHolder<Block, Block> signalLed1Block = blocks.register("signal_led_1", () -> JRMBlocks.signalLed1);
    private static final DeferredHolder<Item, Item> signalLed1Item = items.register("signal_led_1", () -> JRMItems.signalLed1);
    private static final DeferredHolder<Block, Block> railroadCrossingBlock = blocks.register("railroad_crossing", () -> JRMBlocks.railroadCrossing);
    private static final DeferredHolder<Item, Item> railroadCrossingItem = items.register("railroad_crossing", () -> JRMItems.railroadCrossing);
    private static final DeferredHolder<Block, Block> atsSBeaconBlock = blocks.register("ats_s", () -> JRMBlocks.atsSBeacon);
    private static final DeferredHolder<Item, Item> atsSBeaconItem = items.register("ats_s", () -> JRMItems.atsSBeacon);
    private static final DeferredHolder<Block, Block> sign1Block = blocks.register("sign_1", () -> JRMBlocks.sign1);
    private static final DeferredHolder<Item, Item> sign1Item = items.register("sign_1", () -> JRMItems.sign1);
    private static final DeferredHolder<Item, Item> trainItem = items.register("train", () -> JRMItems.train);
    private static final DeferredHolder<Item, Item> wrenchItem = items.register("wrench", () -> JRMItems.wrench);

    private static final DeferredHolder<BlockEntityType<?>, BlockEntityType<RailNodeBlockEntity>> railNodeEntity =
            blockEntities.register("rail_node", () -> {
                BlockEntityType<RailNodeBlockEntity> type = BlockEntityType.Builder.of(RailNodeBlockEntity::new, JRMBlocks.railNode).build(null);
                JRMBlockEntities.setRailNode(type);
                return type;
            });
    private static final DeferredHolder<BlockEntityType<?>, BlockEntityType<SpeedLimitSignBlockEntity>>
            speedLimitSignEntity =
            blockEntities.register("speed_limit_sign", () -> {
                BlockEntityType<SpeedLimitSignBlockEntity> type = BlockEntityType.Builder.of(SpeedLimitSignBlockEntity::new, JRMBlocks.speedLimitSign).build(null);
                JRMBlockEntities.setSpeedLimitSign(type);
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

    private static final DeferredHolder<EntityType<?>, EntityType<TrainEntity>> trainEntity =
            entities.register("train", () -> {
                EntityType<TrainEntity> type = EntityType.Builder.of(TrainEntity::new, MobCategory.MISC)
                        .sized(1.4f, 1.1f)
                        .clientTrackingRange(64)
                        .updateInterval(1)
                        .build(resourceId("train").toString());
                JRMEntities.setTrain(type);
                return type;
            });

    private static final DeferredHolder<EntityType<?>, EntityType<TrainBogieEntity>> bogieEntity =
            entities.register("train_bogie", () -> {
                EntityType<TrainBogieEntity> type = EntityType.Builder.of(TrainBogieEntity::new, MobCategory.MISC)
                        .sized(0.9f, 0.6f)
                        .clientTrackingRange(64)
                        .updateInterval(1)
                        .build(resourceId("train_bogie").toString());
                JRMEntities.setTrainBogie(type);
                return type;
            });

    private static final DeferredHolder<EntityType<?>, EntityType<TrainSeatEntity>> seatEntity =
            entities.register("train_seat", () -> {
                EntityType<TrainSeatEntity> type = EntityType.Builder.of(TrainSeatEntity::new, MobCategory.MISC)
                        .sized(0.6f, 0.9f)
                        .clientTrackingRange(64)
                        .updateInterval(1)
                        .build(resourceId("train_seat").toString());
                JRMEntities.setTrainSeat(type);
                return type;
            });

    private static final DeferredHolder<CreativeModeTab, CreativeModeTab> mainTab =
            tabs.register("main", () -> CreativeModeTab.builder()
                    .title(Component.translatable("itemGroup.jrm"))
                    .icon(() -> new ItemStack(JRMItems.railNode))
                    .displayItems((params, output) -> {
                        output.accept(JRMItems.railNode);
                        output.accept(JRMItems.speedLimitSign);
                        output.accept(JRMItems.directionalSpeedLimitSign);
                        output.accept(JRMItems.signalLed1);
                        output.accept(JRMItems.railroadCrossing);
                        output.accept(JRMItems.atsSBeacon);
                        output.accept(JRMItems.sign1);
                        output.accept(JRMItems.train);
                        output.accept(JRMItems.wrench);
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
