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
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.jetbrains.annotations.Nullable;
import net.minecraft.world.phys.BlockHitResult;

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
    public static final Block atsSBeacon = registerTrackBeaconBlock("ats_s", "ats_s", 1.0f, "beacon", true, false);
    public static final Block atsPBeacon = registerTrackBeaconBlock("ats_p", "ats_p", 1.0f, "plate", true, false);
    public static final Block atsPStopBeacon = registerTrackBeaconBlock("ats_p_stop", "ats_p", 1.0f, "plate", true, false);
    public static final Block sign1 = registerSignStandBlock("sign_1", 1.0f, "", true, false);
    public static final Block stationSignTop = registerCeilingSignBlock("station_sign_top", 1.0f, "", false);
    public static final Block stationSignEntrance = registerWallStationSignBlock("station_sign_entrance", 1.0f, "", false);
    public static final Block fluorescentLightCeiling = registerFluorescentLightCeilingBlock("fluorescent_light_ceiling", 1.0f, "", false);
    public static final Block railwaySign = registerRailwaySignBlock("railway_sign", 1.0f, "pole", true, false);
    public static final Block railwayPids1980 = registerRailwayPidsBlock("railway_pids_1980", 1.0f, "", true, false);
    public static final Block lcdRailwayPids = registerRailwayPidsBlock("lcd_railway_pids", 1.0f, "", true, false);
    public static final Block canopyPole = registerLightPassDirectionalBlock();
    public static final Block canopyPoleFascia = registerLightPassDirectionalBlock();
    public static final Block canopyPoleFasciaTeeSouth = registerLightPassDirectionalBlock();
    public static final Block canopyPoleFasciaCross = registerLightPassDirectionalBlock();
    public static final Block canopyRoof = registerCanopyRoofBlock();
    public static final Block canopySoffitTall = registerLightPassDirectionalBlock();
    public static final Block canopySoffitShort = registerLightPassDirectionalBlock();
    public static final Block canopyFascia = registerLightPassDirectionalBlock();
    public static final Block canopyFasciaCornerSw = registerLightPassDirectionalBlock();
    public static final Block canopyFasciaCornerNw = registerLightPassDirectionalBlock();
    public static final Block canopyFasciaCornerSe = registerLightPassDirectionalBlock();
    public static final Block canopyFasciaCornerNe = registerLightPassDirectionalBlock();
    public static final Block canopyFasciaTeeNorthTall = registerLightPassDirectionalBlock();
    public static final Block canopyFasciaTeeSouthTall = registerLightPassDirectionalBlock();
    public static final Block canopyFasciaTeeSouthShort = registerLightPassDirectionalBlock();
    public static final Block canopyFasciaTeeNorthShort = registerLightPassDirectionalBlock();
    public static final Block canopyFasciaCross = registerLightPassDirectionalBlock();
    public static final Block stationFence = registerStationFenceBlock();
    public static final Block stationFenceCorner = registerStationFenceCornerBlock();
    public static final Block bench1 = registerLightPassDirectionalBlock();
    public static final Block bench2 = registerLightPassDirectionalBlock();
    public static final Block bench3 = registerLightPassDirectionalBlock();
    public static final Block platformBlock1 = registerDirectionalBlock();
    public static final Block platformBlock2 = registerDirectionalBlock();
    public static final Block platformBlock3 = registerDirectionalBlock();
    public static final Block platformBlock4 = registerDirectionalBlock();
    public static final Block concrete1 = registerDirectionalBlock();
    public static final Block concrete2 = registerDirectionalBlock();
    public static final Block concrete3 = registerDirectionalBlock();
    public static final Block concreteBottom = registerDirectionalBlock();
    public static final Block interiorCeiling = registerDirectionalBlock();
    public static final Block interiorCeilingRoof = registerDirectionalBlock();
    public static final Block stationCeiling = registerDirectionalBlock();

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

    private static ObjModelBlock registerCeilingSignBlock(String id, float scale, String anchorPrefix, boolean autoFitToBlock) {
        ObjModelBlock block = new SignStandBlock(BlockBehaviour.Properties.of()
                .strength(0.2f)
                .sound(SoundType.METAL)
                .noOcclusion()
                .noCollission(), ResourceLocation.fromNamespaceAndPath(Constants.MOD_ID, id),
                scale, anchorPrefix, false, autoFitToBlock) {
            @Override
            public @Nullable BlockState getStateForPlacement(BlockPlaceContext context) {
                return context.getClickedFace() == Direction.DOWN
                        ? super.getStateForPlacement(context)
                        : null;
            }
        };
        objBlocks.put(id, block);
        return block;
    }

    private static ObjModelBlock registerWallStationSignBlock(String id, float scale, String anchorPrefix, boolean autoFitToBlock) {
        ObjModelBlock block = new SignStandBlock(BlockBehaviour.Properties.of()
                .strength(0.2f)
                .sound(SoundType.METAL)
                .noOcclusion()
                .noCollission(), ResourceLocation.fromNamespaceAndPath(Constants.MOD_ID, id),
                scale, anchorPrefix, false, autoFitToBlock) {
            @Override
            public @Nullable BlockState getStateForPlacement(BlockPlaceContext context) {
                return context.getClickedFace().getAxis().isHorizontal()
                        ? super.getStateForPlacement(context)
                        : null;
            }
        };
        objBlocks.put(id, block);
        return block;
    }

    private static ObjModelBlock registerFluorescentLightCeilingBlock(String id, float scale, String anchorPrefix, boolean autoFitToBlock) {
        ObjModelBlock block = new ObjModelBlock(BlockBehaviour.Properties.of()
                .strength(0.2f)
                .sound(SoundType.METAL)
                .noOcclusion()
                .noCollission()
                .lightLevel(state -> state.getValue(BlockStateProperties.LIT) ? 15 : 0),
                ResourceLocation.fromNamespaceAndPath(Constants.MOD_ID, id),
                scale, anchorPrefix, false, autoFitToBlock, ObjModelBlock.PlacementMode.SNAP_ATTACHMENT) {
            {
                registerDefaultState(defaultBlockState().setValue(BlockStateProperties.LIT, true));
            }

            @Override
            public @Nullable BlockState getStateForPlacement(BlockPlaceContext context) {
                if (context.getClickedFace() != Direction.DOWN) {
                    return null;
                }

                BlockState placementState = super.getStateForPlacement(context);
                return placementState == null ? null : placementState.setValue(BlockStateProperties.LIT, true);
            }

            @Override
            protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos blockPos, Player player, BlockHitResult hitResult) {
                if (level.isClientSide) {
                    return InteractionResult.SUCCESS;
                }

                level.setBlock(blockPos, state.cycle(BlockStateProperties.LIT), UPDATE_ALL);
                return InteractionResult.CONSUME;
            }

            @Override
            protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
                super.createBlockStateDefinition(builder);
                builder.add(BlockStateProperties.LIT);
            }
        };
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
            String id, String modelId, float scale, String anchorPrefix, boolean anchorToFloor, boolean autoFitToBlock
    ) {
        ObjTrackBeaconBlock block = new ObjTrackBeaconBlock(BlockBehaviour.Properties.of()
                .strength(0.2f)
                .sound(SoundType.METAL)
                .noOcclusion()
                .noCollission(), ResourceLocation.fromNamespaceAndPath(Constants.MOD_ID, modelId),
                scale, anchorPrefix, anchorToFloor, autoFitToBlock);
        objBlocks.put(id, block);
        return block;
    }

    private static Block registerDirectionalBlock() {
        return new DirectionalBlock(BlockBehaviour.Properties.of()
                .strength(1.5f)
                .sound(SoundType.STONE));
    }

    private static Block registerLightPassDirectionalBlock() {
        VoxelShape shape = Shapes.block();
        return registerLightPassDirectionalBlock(shape, shape, shape, shape);
    }

    private static Block registerLightPassDirectionalBlock(VoxelShape northShape, VoxelShape southShape, VoxelShape westShape, VoxelShape eastShape) {
        return registerLightPassDirectionalBlock(northShape, southShape, westShape, eastShape, northShape, southShape, westShape, eastShape);
    }

    private static Block registerLightPassDirectionalBlock(VoxelShape northShape, VoxelShape southShape, VoxelShape westShape, VoxelShape eastShape, VoxelShape northCollisionShape, VoxelShape southCollisionShape, VoxelShape westCollisionShape, VoxelShape eastCollisionShape) {
        return new DirectionalBlock(BlockBehaviour.Properties.of()
                .strength(0.5f)
                .sound(SoundType.METAL)
                .noOcclusion()) {
            @Override
            public VoxelShape getShape(BlockState state, BlockGetter level, BlockPos blockPos, CollisionContext context) {
                return switch (state.getValue(BlockStateProperties.HORIZONTAL_FACING)) {
                    case NORTH -> northShape;
                    case SOUTH -> southShape;
                    case WEST -> westShape;
                    case EAST -> eastShape;
                    default -> throw new IllegalStateException();
                };
            }

            @Override
            public VoxelShape getCollisionShape(BlockState state, BlockGetter level, BlockPos blockPos, CollisionContext context) {
                return switch (state.getValue(BlockStateProperties.HORIZONTAL_FACING)) {
                    case NORTH -> northCollisionShape;
                    case SOUTH -> southCollisionShape;
                    case WEST -> westCollisionShape;
                    case EAST -> eastCollisionShape;
                    default -> throw new IllegalStateException();
                };
            }

            @Override
            public boolean propagatesSkylightDown(BlockState state, BlockGetter reader, BlockPos blockPos) {
                return true;
            }

            @Override
            public int getLightBlock(BlockState state, BlockGetter level, BlockPos blockPos) {
                return 0;
            }

            @Override
            public float getShadeBrightness(BlockState state, BlockGetter level, BlockPos blockPos) {
                return 1.0f;
            }

            @Override
            public boolean useShapeForLightOcclusion(BlockState state) {
                return false;
            }
        };
    }

    private static Block registerStationFenceBlock() {
        VoxelShape northShape = Block.box(0, 0, 15, 16, 16, 16);
        VoxelShape southShape = Block.box(0, 0, 0, 16, 16, 1);
        VoxelShape westShape = Block.box(15, 0, 0, 16, 16, 16);
        VoxelShape eastShape = Block.box(0, 0, 0, 1, 16, 16);
        return registerLightPassDirectionalBlock(
                northShape, southShape, westShape, eastShape,
                Block.box(0, 0, 15, 16, 24, 16),
                Block.box(0, 0, 0, 16, 24, 1),
                Block.box(15, 0, 0, 16, 24, 16),
                Block.box(0, 0, 0, 1, 24, 16)
        );
    }

    private static Block registerStationFenceCornerBlock() {
        VoxelShape northShape = Shapes.or(Block.box(0, 0, 15, 16, 16, 16), Block.box(0, 0, 0, 1, 16, 16));
        VoxelShape southShape = Shapes.or(Block.box(0, 0, 0, 16, 16, 1), Block.box(15, 0, 0, 16, 16, 16));
        VoxelShape westShape = Shapes.or(Block.box(15, 0, 0, 16, 16, 16), Block.box(0, 0, 15, 16, 16, 16));
        VoxelShape eastShape = Shapes.or(Block.box(0, 0, 0, 1, 16, 16), Block.box(0, 0, 0, 16, 16, 1));
        return registerLightPassDirectionalBlock(
                northShape, southShape, westShape, eastShape,
                Shapes.or(Block.box(0, 0, 15, 16, 24, 16), Block.box(0, 0, 0, 1, 24, 16)),
                Shapes.or(Block.box(0, 0, 0, 16, 24, 1), Block.box(15, 0, 0, 16, 24, 16)),
                Shapes.or(Block.box(15, 0, 0, 16, 24, 16), Block.box(0, 0, 15, 16, 24, 16)),
                Shapes.or(Block.box(0, 0, 0, 1, 24, 16), Block.box(0, 0, 0, 16, 24, 1))
        );
    }

    private static Block registerCanopyRoofBlock() {
        VoxelShape canopyRoofShape = Block.box(0, 0, 0, 16, 4, 16);
        return registerLightPassDirectionalBlock(canopyRoofShape, canopyRoofShape, canopyRoofShape, canopyRoofShape);
    }

    public static double ceilingMountedLightSurfaceY(Block block) {
        if (block == canopySoffitTall
                || block == canopyFasciaTeeNorthTall
                || block == canopyFasciaTeeSouthTall
                || block == canopyFasciaCross) {
            return 1.0 + (8.0 / 16.0);
        }

        if (block == canopyPoleFascia
                || block == canopyPoleFasciaTeeSouth
                || block == canopyPoleFasciaCross
                || block == canopySoffitShort
                || block == canopyFascia
                || block == canopyFasciaCornerSw
                || block == canopyFasciaCornerNw
                || block == canopyFasciaCornerSe
                || block == canopyFasciaCornerNe
                || block == canopyFasciaTeeNorthShort
                || block == canopyFasciaTeeSouthShort) {
            return 1.0 + (9.0 / 16.0);
        }

        return 1.0;
    }

    public static boolean supportsTracksideModel(Block block) {
        return block instanceof ObjSignalBlock || block instanceof ObjCrossingBlock || block instanceof DirectionalSpeedLimitSignBlock;
    }

    public static Collection<ObjModelBlock> getObjBlocks() {
        return Collections.unmodifiableCollection(objBlocks.values());
    }
}
