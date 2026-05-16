package com.dooji.jrm.registry;

import com.dooji.jrm.block.DirectionalBlock;
import com.dooji.jrm.Constants;
import com.dooji.jrm.obj.ObjCrossingBlock;
import com.dooji.jrm.obj.ObjDualRouteSignalBlock;
import com.dooji.jrm.obj.ObjModelBlock;
import com.dooji.jrm.obj.ObjSignalBlock;
import com.dooji.jrm.obj.ObjTrackBeaconBlock;
import com.dooji.jrm.obj.RailwayPidsBlock;
import com.dooji.jrm.obj.RailwaySignBlock;
import com.dooji.jrm.obj.SignStandBlock;
import com.dooji.jrm.rail.RailNodeBlock;
import com.dooji.jrm.rail.block.DirectionalSpeedLimitSignBlock;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockBehaviour;

import java.util.Collection;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;

public class JRMBlocks {
    public static final Block railNode = new RailNodeBlock(BlockBehaviour.Properties.of()
            .strength(0.6f)
            .sound(SoundType.STONE)
            .noOcclusion());

    public static final Block directionalSpeedLimitSign = new DirectionalSpeedLimitSignBlock(BlockBehaviour.Properties.of()
            .strength(0.5f)
            .sound(SoundType.METAL)
            .noOcclusion()
            .noCollission());

    private static final Map<String, ObjModelBlock> objBlocks = new LinkedHashMap<>();

    public static final Block signalLed1 = registerSignalBlock("signal_led_1", 1.0f, "Cube.015", true, false, new String[]{"led_1", "led_2", "led_3"}, new int[]{0x00FF00, 0xFFCC00, 0xFF0000}, false, 0x111111);
    public static final Block signalLed2 = registerDualRouteSignalBlock("signal_led_2", 1.0f, "Cube.015", true, false, new String[]{"led_1", "led_2", "led_3", "led_4", "led_5", "led_6"}, new int[]{0x00FF00, 0xFFCC00, 0xFF0000, 0x00FF00, 0xFFCC00, 0xFF0000}, false, 0x111111);
    public static final Block railroadCrossing = registerCrossingBlock("railroad_crossing", 1.0f, "pole", true, false, new String[]{"led_1", "led_2"}, new int[]{0xFF0000, 0xFF0000}, false, 0x111111);
    public static final Block atsSBeacon = registerTrackBeaconBlock("ats_s", 1.0f, "beacon", true, false);
    public static final Block sign1 = registerSignStandBlock("sign_1", 1.0f, "", true, false);
    public static final Block railwaySign = registerRailwaySignBlock("railway_sign", 1.0f, "pole", true, false);
    public static final Block railwayPids1980 = registerRailwayPidsBlock("railway_pids_1980", 1.0f, "", true, false);
    public static final Block platformBlock1 = registerDirectionalBlock();
    public static final Block platformBlock2 = registerDirectionalBlock();
    public static final Block platformBlock3 = registerDirectionalBlock();
    public static final Block platformBlock4 = registerDirectionalBlock();
    public static final Block concrete1 = registerDirectionalBlock();
    public static final Block concrete2 = registerDirectionalBlock();

    private static ObjModelBlock registerSignStandBlock(String id, float scale, String anchorPrefix, boolean anchorToFloor, boolean autoFitToBlock) {
        ObjModelBlock block = new SignStandBlock(BlockBehaviour.Properties.of()
                .strength(0.2f)
                .sound(SoundType.METAL)
                .noOcclusion()
                .noCollission(), ResourceLocation.fromNamespaceAndPath(Constants.MOD_ID, id),
                scale, anchorPrefix, anchorToFloor, autoFitToBlock);
        objBlocks.put(id, block);
        return block;
    }

    private static ObjModelBlock registerRailwayPidsBlock(String id, float scale, String anchorPrefix, boolean anchorToFloor, boolean autoFitToBlock) {
        ObjModelBlock block = new RailwayPidsBlock(BlockBehaviour.Properties.of()
                .strength(0.2f)
                .sound(SoundType.METAL)
                .noOcclusion()
                .noCollission(), ResourceLocation.fromNamespaceAndPath(Constants.MOD_ID, id),
                scale, anchorPrefix, anchorToFloor, autoFitToBlock);
        objBlocks.put(id, block);
        return block;
    }

    private static ObjModelBlock registerRailwaySignBlock(String id, float scale, String anchorPrefix, boolean anchorToFloor, boolean autoFitToBlock) {
        ObjModelBlock block = new RailwaySignBlock(BlockBehaviour.Properties.of()
                .strength(0.2f)
                .sound(SoundType.METAL)
                .noOcclusion()
                .noCollission(), ResourceLocation.fromNamespaceAndPath(Constants.MOD_ID, id),
                scale, anchorPrefix, anchorToFloor, autoFitToBlock);
        objBlocks.put(id, block);
        return block;
    }

    private static ObjSignalBlock registerSignalBlock(
            String id, float scale, String anchorPrefix, boolean anchorToFloor,
            boolean autoFitToBlock, String[] ledNames, int[] ledColors, boolean tintOffWhenOff,
            int offTintColor
    ) {
        ObjSignalBlock block = new ObjSignalBlock(BlockBehaviour.Properties.of()
                .strength(0.2f)
                .sound(SoundType.METAL)
                .noOcclusion()
                .noCollission(), ResourceLocation.fromNamespaceAndPath(Constants.MOD_ID, id),
                scale, anchorPrefix, anchorToFloor, autoFitToBlock, ledNames, ledColors, tintOffWhenOff, offTintColor);
        objBlocks.put(id, block);
        return block;
    }

    private static ObjSignalBlock registerDualRouteSignalBlock(
            String id, float scale, String anchorPrefix, boolean anchorToFloor,
            boolean autoFitToBlock, String[] ledNames, int[] ledColors, boolean tintOffWhenOff,
            int offTintColor
    ) {
        ObjSignalBlock block = new ObjDualRouteSignalBlock(BlockBehaviour.Properties.of()
                .strength(0.2f)
                .sound(SoundType.METAL)
                .noOcclusion()
                .noCollission(), ResourceLocation.fromNamespaceAndPath(Constants.MOD_ID, id),
                scale, anchorPrefix, anchorToFloor, autoFitToBlock, ledNames, ledColors, tintOffWhenOff, offTintColor);
        objBlocks.put(id, block);
        return block;
    }

    private static ObjCrossingBlock registerCrossingBlock(
            String id, float scale, String anchorPrefix, boolean anchorToFloor,
            boolean autoFitToBlock, String[] ledNames, int[] ledColors, boolean tintOffWhenOff,
            int offTintColor
    ) {
        ObjCrossingBlock block = new ObjCrossingBlock(
                BlockBehaviour.Properties.of().strength(0.2f).sound(SoundType.METAL).noOcclusion().noCollission(),
                ResourceLocation.fromNamespaceAndPath(Constants.MOD_ID, id),
                scale, anchorPrefix, anchorToFloor, autoFitToBlock, ledNames, ledColors, tintOffWhenOff, offTintColor,
                ObjCrossingBlock.BarrierAxis.Z, false, 0.0f
        );
        
        objBlocks.put(id, block);
        return block;
    }

    private static ObjTrackBeaconBlock registerTrackBeaconBlock(
            String id, float scale, String anchorPrefix, boolean anchorToFloor, boolean autoFitToBlock
    ) {
        ObjTrackBeaconBlock block = new ObjTrackBeaconBlock(BlockBehaviour.Properties.of()
                .strength(0.2f)
                .sound(SoundType.METAL)
                .noOcclusion()
                .noCollission(), ResourceLocation.fromNamespaceAndPath(Constants.MOD_ID, id),
                scale, anchorPrefix, anchorToFloor, autoFitToBlock);
        objBlocks.put(id, block);
        return block;
    }

    private static Block registerDirectionalBlock() {
        return new DirectionalBlock(BlockBehaviour.Properties.of()
                .strength(1.5f)
                .sound(SoundType.STONE));
    }

    public static Collection<ObjModelBlock> getObjBlocks() {
        return Collections.unmodifiableCollection(objBlocks.values());
    }
}
