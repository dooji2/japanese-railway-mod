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
import net.fabricmc.fabric.api.itemgroup.v1.FabricItemGroup;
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
    private static final ResourceLocation tabId = ResourceLocation.fromNamespaceAndPath(Constants.MOD_ID, "main");

    public static void init() {
        ResourceLocation railId = resourceId("rail_node");
        registerBlockWithItem(railId, JRMBlocks.railNode, JRMItems.railNode);

        ResourceLocation speedLimitId = resourceId("speed_limit_sign");
        registerBlockWithItem(speedLimitId, JRMBlocks.speedLimitSign, JRMItems.speedLimitSign);

        ResourceLocation directionalSpeedLimitId = resourceId("speed_limit_sign_directional");
        registerBlockWithItem(directionalSpeedLimitId, JRMBlocks.directionalSpeedLimitSign, JRMItems.directionalSpeedLimitSign);

        ResourceLocation signalLedId = resourceId("signal_led_1");
        registerBlockWithItem(signalLedId, JRMBlocks.signalLed1, JRMItems.signalLed1);

        ResourceLocation railroadCrossingId = resourceId("railroad_crossing");
        registerBlockWithItem(railroadCrossingId, JRMBlocks.railroadCrossing, JRMItems.railroadCrossing);

        ResourceLocation atsBeaconId = resourceId("ats_s");
        registerBlockWithItem(atsBeaconId, JRMBlocks.atsSBeacon, JRMItems.atsSBeacon);

        ResourceLocation signId = resourceId("sign_1");
        registerBlockWithItem(signId, JRMBlocks.sign1, JRMItems.sign1);

        Registry.register(BuiltInRegistries.ITEM, resourceId("train"), JRMItems.train);
        Registry.register(BuiltInRegistries.ITEM, resourceId("wrench"), JRMItems.wrench);

        BlockEntityType<RailNodeBlockEntity> railNodeType = BlockEntityType.Builder.of(RailNodeBlockEntity::new, JRMBlocks.railNode).build(null);
        JRMBlockEntities.setRailNode(railNodeType);
        Registry.register(BuiltInRegistries.BLOCK_ENTITY_TYPE, railId, railNodeType);

        BlockEntityType<SpeedLimitSignBlockEntity> speedLimitType = BlockEntityType.Builder.of(SpeedLimitSignBlockEntity::new, JRMBlocks.speedLimitSign).build(null);
        JRMBlockEntities.setSpeedLimitSign(speedLimitType);
        Registry.register(BuiltInRegistries.BLOCK_ENTITY_TYPE, speedLimitId, speedLimitType);

        BlockEntityType<DirectionalSpeedLimitSignBlockEntity> directionalSpeedLimitType = BlockEntityType.Builder.of(DirectionalSpeedLimitSignBlockEntity::new, JRMBlocks.directionalSpeedLimitSign).build(null);
        JRMBlockEntities.setDirectionalSpeedLimitSign(directionalSpeedLimitType);
        Registry.register(BuiltInRegistries.BLOCK_ENTITY_TYPE, directionalSpeedLimitId, directionalSpeedLimitType);

        BlockEntityType<ObjModelBlockEntity> objModelType = BlockEntityType.Builder.of(ObjModelBlockEntity::new, JRMBlocks.getObjBlocks().toArray(new Block[0])).build(null);
        JRMBlockEntities.setObjModel(objModelType);
        Registry.register(BuiltInRegistries.BLOCK_ENTITY_TYPE, resourceId("obj_model"), objModelType);

        MenuType<SpeedLimitSignMenu> speedLimitMenu = new MenuType<>(SpeedLimitSignMenu::new, FeatureFlags.VANILLA_SET);
        JRMMenus.setSpeedLimitSign(speedLimitMenu);
        Registry.register(BuiltInRegistries.MENU, speedLimitId, speedLimitMenu);

        EntityType<TrainEntity> trainType = EntityType.Builder.of(TrainEntity::new, MobCategory.MISC)
                .sized(1.4f, 1.1f)
                .clientTrackingRange(64)
                .updateInterval(1)
                .build(resourceId("train").toString());
        JRMEntities.setTrain(trainType);
        Registry.register(BuiltInRegistries.ENTITY_TYPE, resourceId("train"), trainType);

        EntityType<TrainBogieEntity> bogieType = EntityType.Builder.of(TrainBogieEntity::new, MobCategory.MISC)
                .sized(0.9f, 0.6f)
                .clientTrackingRange(64)
                .updateInterval(1)
                .build(resourceId("train_bogie").toString());
        JRMEntities.setTrainBogie(bogieType);
        Registry.register(BuiltInRegistries.ENTITY_TYPE, resourceId("train_bogie"), bogieType);

        EntityType<TrainSeatEntity> seatType = EntityType.Builder.of(TrainSeatEntity::new, MobCategory.MISC)
                .sized(0.6f, 0.9f)
                .clientTrackingRange(64)
                .updateInterval(1)
                .build(resourceId("train_seat").toString());
        JRMEntities.setTrainSeat(seatType);
        Registry.register(BuiltInRegistries.ENTITY_TYPE, resourceId("train_seat"), seatType);

        CreativeModeTab mainTab = FabricItemGroup.builder()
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
                .build();

        Registry.register(BuiltInRegistries.CREATIVE_MODE_TAB, tabId, mainTab);
    }

    private static void registerBlockWithItem(ResourceLocation resourceId, Block block, Item item) {
        Registry.register(BuiltInRegistries.BLOCK, resourceId, block);
        Registry.register(BuiltInRegistries.ITEM, resourceId, item);
    }

    private static ResourceLocation resourceId(String path) {
        return ResourceLocation.fromNamespaceAndPath(Constants.MOD_ID, path);
    }
}
