package com.dooji.jrm.rail;

import com.dooji.jrm.scenario.ScenarioPlatformMarkerRegistry;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceKey;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;

import java.util.HashMap;
import java.util.List;
import java.util.UUID;

public class RailLinkManager {
    private static final HashMap<UUID, Selection> selections = new HashMap<>();

    public static void handleUse(ServerLevel level, BlockPos blockPos, ServerPlayer player, boolean unlinkMode) {
        if (unlinkMode) {
            unlink(level, blockPos);
            selections.remove(player.getUUID());
            return;
        }

        handleSelection(level, player, blockPos);
    }

    public static void handleSelection(ServerLevel level, ServerPlayer player, BlockPos blockPos) {
        Selection selection = selections.get(player.getUUID());
        if (selection == null || !selection.dimension.equals(level.dimension())) {
            selections.put(player.getUUID(), new Selection(level.dimension(), blockPos));
            player.displayClientMessage(Component.translatable("message.jrm.rail_link.first_selected"), true);
            return;
        }

        if (selection.blockPos().equals(blockPos)) {
            selections.remove(player.getUUID());
            player.displayClientMessage(Component.translatable("message.jrm.rail_link.selection_canceled"), true);
            return;
        }

        BlockEntity startEntity = level.getBlockEntity(selection.blockPos());
        BlockEntity endEntity = level.getBlockEntity(blockPos);
        if (!(startEntity instanceof RailNodeBlockEntity a) || !(endEntity instanceof RailNodeBlockEntity b)) {
            BlockState startState = level.getBlockState(selection.blockPos());
            BlockState endState = level.getBlockState(blockPos);
            if (startState.getBlock() instanceof RailNodeBlock && endState.getBlock() instanceof RailNodeBlock) {
                return;
            }

            selections.remove(player.getUUID());
            player.displayClientMessage(Component.translatable("message.jrm.rail_link.selection_canceled"), true);
            return;
        }

        if (!connect(level, a, selection.blockPos(), b, blockPos)) {
            player.displayClientMessage(Component.translatable("message.jrm.rail_link.link_failed"), true);
        }
        selections.remove(player.getUUID());
    }

    private static boolean connect(ServerLevel level, RailNodeBlockEntity a, BlockPos aPos, RailNodeBlockEntity b, BlockPos bPos) {
        boolean addedA = a.addLink(bPos);
        boolean addedB = b.addLink(aPos);
        if (!addedA || !addedB) {
            if (addedA) {
                a.removeLink(bPos);
            }

            if (addedB) {
                b.removeLink(aPos);
            }

            return false;
        }

        RailNetworkRegistry.get(level).refreshNode(level, aPos);
        RailNetworkRegistry.get(level).refreshNode(level, bPos);
        RailSegmentIndex.get(level).refreshNode(level, aPos);
        RailSegmentIndex.get(level).refreshNode(level, bPos);
        return true;
    }

    public static boolean unlink(ServerLevel level, BlockPos blockPos) {
        BlockEntity blockEntity = level.getBlockEntity(blockPos);
        if (!(blockEntity instanceof RailNodeBlockEntity node)) {
            return false;
        }

        List<BlockPos> links = node.getLinkPositions();
        if (links.isEmpty()) {
            return false;
        }

        node.clearLinks();
        RailNetworkRegistry.get(level).removeNode(blockPos);
        RailSegmentIndex.get(level).refreshNode(level, blockPos);

        for (BlockPos link : links) {
            BlockEntity otherBlockEntity = level.getBlockEntity(link);
            if (otherBlockEntity instanceof RailNodeBlockEntity other && other.hasLink(blockPos)) {
                other.removeLink(blockPos);
                RailNetworkRegistry.get(level).refreshNode(level, link);
                RailSegmentIndex.get(level).refreshNode(level, link);
            }
        }

        ScenarioPlatformMarkerRegistry.removeInvalidMarkers(level);
        return true;
    }

    private record Selection(ResourceKey<Level> dimension, BlockPos blockPos) {}
}
