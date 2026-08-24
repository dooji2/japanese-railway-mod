package com.dooji.jrm.rail;

import com.dooji.jrm.Constants;
import com.dooji.jrm.registry.JRMBlockEntities;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;

public class RailNodeBlockEntity extends BlockEntity {
    private BlockPos linkPosA;
    private BlockPos linkPosB;
    private static final ResourceLocation defaultId = ResourceLocation.fromNamespaceAndPath(Constants.MOD_ID, "default");
    private ResourceLocation linkModelIdA = defaultId;
    private ResourceLocation linkModelIdB = defaultId;
    private double linkRailHeightA = RailConfig.defaultRailHeight();
    private double linkRailHeightB = RailConfig.defaultRailHeight();
    private boolean linkElectrifiedA;
    private boolean linkElectrifiedB;

    public RailNodeBlockEntity(BlockPos blockPos, BlockState state) {
        super(JRMBlockEntities.railNode, blockPos, state);
    }

    public @Nullable BlockPos getLinkPos() {
        return linkPosA;
    }

    public @Nullable BlockPos getLinkPosA() {
        return linkPosA;
    }

    public @Nullable BlockPos getLinkPosB() {
        return linkPosB;
    }

    public List<BlockPos> getLinkPositions() {
        List<BlockPos> links = new ArrayList<>(2);
        if (linkPosA != null) {
            links.add(linkPosA);
        }

        if (linkPosB != null && !linkPosB.equals(linkPosA)) {
            links.add(linkPosB);
        }

        return links;
    }

    public boolean hasLink(BlockPos blockPos) {
        if (blockPos == null) {
            return false;
        }

        return blockPos.equals(linkPosA) || blockPos.equals(linkPosB);
    }

    public boolean addLink(BlockPos blockPos) {
        if (blockPos == null || blockPos.equals(worldPosition)) {
            return false;
        }

        if (hasLink(blockPos)) {
            return true;
        }

        if (linkPosA == null) {
            linkPosA = blockPos;
            linkModelIdA = defaultId;
            linkRailHeightA = RailConfig.defaultRailHeight();
            linkElectrifiedA = false;
            sync();
            return true;
        }

        if (linkPosB == null) {
            linkPosB = blockPos;
            linkModelIdB = defaultId;
            linkRailHeightB = RailConfig.defaultRailHeight();
            linkElectrifiedB = false;
            sync();
            return true;
        }

        return false;
    }

    public boolean removeLink(BlockPos blockPos) {
        if (blockPos == null) {
            return false;
        }

        if (blockPos.equals(linkPosA)) {
            linkPosA = null;
            linkModelIdA = defaultId;
            linkRailHeightA = RailConfig.defaultRailHeight();
            linkElectrifiedA = false;
            sync();
            return true;
        }

        if (blockPos.equals(linkPosB)) {
            linkPosB = null;
            linkModelIdB = defaultId;
            linkRailHeightB = RailConfig.defaultRailHeight();
            linkElectrifiedB = false;
            sync();
            return true;
        }

        return false;
    }

    public void clearLinks() {
        if (linkPosA == null && linkPosB == null) {
            return;
        }

        linkPosA = null;
        linkPosB = null;
        linkModelIdA = defaultId;
        linkModelIdB = defaultId;
        linkRailHeightA = RailConfig.defaultRailHeight();
        linkRailHeightB = RailConfig.defaultRailHeight();
        linkElectrifiedA = false;
        linkElectrifiedB = false;
        sync();
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        if (tag.contains("LinkA")) {
            linkPosA = BlockPos.of(tag.getLong("LinkA"));
        } else {
            linkPosA = null;
        }

        if (tag.contains("LinkB")) {
            linkPosB = BlockPos.of(tag.getLong("LinkB"));
        } else {
            linkPosB = null;
        }

        if (tag.contains("LinkModelA")) {
            linkModelIdA = ResourceLocation.tryParse(tag.getString("LinkModelA"));
        }

        if (tag.contains("LinkModelB")) {
            linkModelIdB = ResourceLocation.tryParse(tag.getString("LinkModelB"));
        }

        if (tag.contains("LinkRailHeightA")) {
            linkRailHeightA = tag.getDouble("LinkRailHeightA");
        }

        if (tag.contains("LinkRailHeightB")) {
            linkRailHeightB = tag.getDouble("LinkRailHeightB");
        }

        linkElectrifiedA = tag.getBoolean("LinkElectrifiedA");
        linkElectrifiedB = tag.getBoolean("LinkElectrifiedB");
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        if (linkPosA != null) {
            tag.putLong("LinkA", linkPosA.asLong());
        }

        if (linkPosB != null) {
            tag.putLong("LinkB", linkPosB.asLong());
        }

        if (linkModelIdA != null) {
            tag.putString("LinkModelA", linkModelIdA.toString());
        }

        if (linkModelIdB != null) {
            tag.putString("LinkModelB", linkModelIdB.toString());
        }

        tag.putDouble("LinkRailHeightA", linkRailHeightA);
        tag.putDouble("LinkRailHeightB", linkRailHeightB);
        tag.putBoolean("LinkElectrifiedA", linkElectrifiedA);
        tag.putBoolean("LinkElectrifiedB", linkElectrifiedB);
    }

    @Override
    public @Nullable ClientboundBlockEntityDataPacket getUpdatePacket() {
        return ClientboundBlockEntityDataPacket.create(this);
    }

    @Override
    public CompoundTag getUpdateTag(HolderLookup.Provider registries) {
        return saveCustomOnly(registries);
    }

    private void sync() {
        setChanged();
        if (level != null) {
            if (!level.isClientSide) {
                updateConnectedState();
            }

            level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), 3);
        }
    }

    private void updateConnectedState() {
        if (level == null || isRemoved()) {
            return;
        }

        BlockState state = level.getBlockState(worldPosition);
        if (!(state.getBlock() instanceof RailNodeBlock)) {
            return;
        }
        
        boolean connected = linkPosA != null || linkPosB != null;
        if (state.getValue(RailNodeBlock.connected) != connected) {
            level.setBlock(worldPosition, state.setValue(RailNodeBlock.connected, connected), 3);
        }
    }

    public void setLinkModel(BlockPos blockPos, ResourceLocation modelId, double railHeight, boolean electrified) {
        if (blockPos.equals(linkPosA)) {
            linkModelIdA = modelId;
            linkRailHeightA = railHeight;
            linkElectrifiedA = electrified;
        }

        if (blockPos.equals(linkPosB)) {
            linkModelIdB = modelId;
            linkRailHeightB = railHeight;
            linkElectrifiedB = electrified;
        }

        if (level != null && !level.isClientSide && hasLink(blockPos)) {
            RailNetworkRegistry.get(level).refreshSegment(level, worldPosition, blockPos);
        }

        sync();
    }

    public ResourceLocation getLinkModelId(BlockPos blockPos) {
        if (blockPos.equals(linkPosA)) {
            return linkModelIdA;
        }

        if (blockPos.equals(linkPosB)) {
            return linkModelIdB;
        }

        return defaultId;
    }

    public double getLinkRailHeight(BlockPos blockPos) {
        if (blockPos.equals(linkPosA)) {
            return linkRailHeightA;
        }

        if (blockPos.equals(linkPosB)) {
            return linkRailHeightB;
        }

        return RailConfig.defaultRailHeight();
    }

    public boolean isLinkElectrified(BlockPos blockPos) {
        if (blockPos.equals(linkPosA)) {
            return linkElectrifiedA;
        }

        if (blockPos.equals(linkPosB)) {
            return linkElectrifiedB;
        }

        return false;
    }

    public static ResourceLocation getSegmentModelId(Level level, RailSegment railSegment) {
        ResourceLocation clientModelId = RailClientSegmentCache.getModelId(level, railSegment);
        if (clientModelId != null && !clientModelId.equals(defaultId)) {
            return clientModelId;
        }

        RailNetworkRegistry railNetworkRegistry = RailNetworkRegistry.get(level);
        ResourceLocation modelId = railNetworkRegistry.getModelId(railSegment);
        if (modelId != null && !modelId.equals(defaultId)) {
            return modelId;
        }

        BlockEntity start = level.getBlockEntity(railSegment.startPos());
        if (start instanceof RailNodeBlockEntity railNode) {
            return railNode.getLinkModelId(railSegment.endPos());
        }

        return defaultId;
    }

    public static double getSegmentRailHeight(Level level, RailSegment railSegment) {
        Double clientRailHeight = RailClientSegmentCache.getRailHeight(level, railSegment);
        if (clientRailHeight != null && Math.abs(clientRailHeight - RailConfig.defaultRailHeight()) > 1.0e-9) {
            return clientRailHeight;
        }

        RailNetworkRegistry railNetworkRegistry = RailNetworkRegistry.get(level);
        double railHeight = railNetworkRegistry.getRailHeight(railSegment);
        if (Math.abs(railHeight - RailConfig.defaultRailHeight()) > 1.0e-9) {
            return railHeight;
        }

        BlockEntity start = level.getBlockEntity(railSegment.startPos());
        if (start instanceof RailNodeBlockEntity railNode) {
            return railNode.getLinkRailHeight(railSegment.endPos());
        }

        BlockEntity end = level.getBlockEntity(railSegment.endPos());
        if (end instanceof RailNodeBlockEntity railNode) {
            return railNode.getLinkRailHeight(railSegment.startPos());
        }

        return RailConfig.defaultRailHeight();
    }
}
