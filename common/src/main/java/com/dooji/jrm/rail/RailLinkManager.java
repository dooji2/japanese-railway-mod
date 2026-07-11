package com.dooji.jrm.rail;

import com.dooji.jrm.network.SelectionHintPayload;
import com.dooji.jrm.platform.Services;
import com.dooji.jrm.scenario.ScenarioPlatformMarkerRegistry;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;

import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.UUID;

public class RailLinkManager {
    private static final HashMap<UUID, Selection> selections = new HashMap<>();

    public static void handleUse(ServerLevel level, BlockPos blockPos, ServerPlayer player, boolean unlinkMode) {
        if (unlinkMode) {
            unlink(level, blockPos);
            selections.remove(player.getUUID());
            clearHint(player);
            return;
        }

        handleSelection(level, player, blockPos);
    }

    public static void handleSelection(ServerLevel level, ServerPlayer player, BlockPos blockPos) {
        Selection selection = selections.get(player.getUUID());
        if (selection == null || !selection.dimension.equals(level.dimension())) {
            selections.put(player.getUUID(), new Selection(level.dimension(), blockPos));
            showHint(player, "message.jrm.rail_link.first_selected");
            return;
        }

        if (selection.blockPos().equals(blockPos)) {
            selections.remove(player.getUUID());
            clearHint(player);
            player.displayClientMessage(Component.translatable("message.jrm.rail_link.selection_canceled"), true);
            return;
        }

        BlockState startState = level.getBlockState(selection.blockPos());
        BlockState endState = level.getBlockState(blockPos);
        if (!(startState.getBlock() instanceof RailNodeBlock) || !(endState.getBlock() instanceof RailNodeBlock)) {
            selections.remove(player.getUUID());
            clearHint(player);
            player.displayClientMessage(Component.translatable("message.jrm.rail_link.selection_canceled"), true);
            return;
        }

        RailNodeBlockEntity a = (RailNodeBlockEntity) level.getBlockEntity(selection.blockPos());
        RailNodeBlockEntity b = (RailNodeBlockEntity) level.getBlockEntity(blockPos);
        clearHint(player);
        if (!connect(level, a, selection.blockPos(), b, blockPos)) {
            player.displayClientMessage(Component.translatable("message.jrm.rail_link.link_failed"), true);
        }
        selections.remove(player.getUUID());
    }

    public static void tick(MinecraftServer server) {
        Iterator<Map.Entry<UUID, Selection>> iterator = selections.entrySet().iterator();
        while (iterator.hasNext()) {
            Map.Entry<UUID, Selection> entry = iterator.next();
            ServerPlayer player = server.getPlayerList().getPlayer(entry.getKey());
            if (player == null) {
                iterator.remove();
                continue;
            }

            Selection selection = entry.getValue();
            if (!player.level().dimension().equals(selection.dimension())) {
                iterator.remove();
                clearHint(player);
                continue;
            }

            if (!(player.serverLevel().getBlockState(selection.blockPos()).getBlock() instanceof RailNodeBlock)) {
                iterator.remove();
                clearHint(player);
            }
        }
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

    private static void showHint(ServerPlayer player, String messageKey) {
        Services.PLATFORM.sendToPlayer(player, new SelectionHintPayload(SelectionHintPayload.Source.RAIL_LINK, messageKey));
    }

    private static void clearHint(ServerPlayer player) {
        Services.PLATFORM.sendToPlayer(player, SelectionHintPayload.clear(SelectionHintPayload.Source.RAIL_LINK));
    }

    private record Selection(ResourceKey<Level> dimension, BlockPos blockPos) {}
}
