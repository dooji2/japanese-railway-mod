package com.dooji.jrm.api;

import com.dooji.jrm.obj.ObjModelBlock;
import com.dooji.jrm.obj.ObjModelBlockEntity;
import com.dooji.jrm.obj.behavior.ObjBlockBehavior;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockBehaviour;

import java.util.Collection;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.function.Supplier;

public final class JRMObjApi {
    private static final Map<ResourceLocation, ObjModelBlock> registeredBlocks = new LinkedHashMap<>();

    private JRMObjApi() {
    }

    public static ObjModelBlock objBlock(
            BlockBehaviour.Properties properties,
            ResourceLocation modelId,
            float modelScale,
            String anchorPartPrefix,
            boolean anchorToFloor,
            boolean autoFitToBlock,
            ObjModelBlock.PlacementMode placementMode,
            Supplier<? extends BlockEntityType<? extends ObjModelBlockEntity>> blockEntityTypeSupplier,
            Supplier<? extends ObjBlockBehavior> behaviorSupplier
    ) {
        String prefix = anchorPartPrefix != null ? anchorPartPrefix : "";
        return new ObjModelBlock(
                properties,
                modelId,
                modelScale,
                prefix,
                anchorToFloor,
                autoFitToBlock,
                placementMode,
                blockEntityTypeSupplier
        ) {
            @Override
            public ObjBlockBehavior createBehavior() {
                ObjBlockBehavior behavior = behaviorSupplier.get();
                return behavior != null ? behavior : ObjBlockBehavior.EMPTY;
            }
        };
    }

    public static <T extends ObjModelBlock> T registerObjBlock(ResourceLocation blockId, T block) {
        registeredBlocks.put(blockId, block);
        return block;
    }

    public static BlockEntityType<ObjModelBlockEntity> createBlockEntityType(Block... blocks) {
        return BlockEntityType.Builder.of(ObjModelBlockEntity::new, blocks).build(null);
    }

    public static Collection<ObjModelBlock> registeredObjBlocks() {
        return Collections.unmodifiableCollection(registeredBlocks.values());
    }
}
