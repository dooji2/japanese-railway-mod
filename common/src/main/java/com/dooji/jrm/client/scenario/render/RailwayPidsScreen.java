package com.dooji.jrm.client.scenario.render;

import com.dooji.jrm.client.gui.RailwayPidsOverlayScreen;
import com.dooji.jrm.client.model.PidsModelRegistry;
import com.dooji.jrm.client.model.PidsModelRegistry.PidsModel;
import com.dooji.jrm.client.scenario.ScenarioPlatformMarkerClient;
import com.dooji.jrm.client.scenario.ScenarioPlatformMarkerClient.PlatformOption;
import com.dooji.jrm.network.RailwayPidsConfigPayload;
import com.dooji.jrm.network.ScenarioMarkersRequestPayload;
import com.dooji.jrm.obj.ObjModelBlockEntity;
import com.dooji.jrm.platform.Services;
import com.dooji.jrm.rail.menu.RailwayPidsMenu;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;

import java.util.ArrayList;
import java.util.List;

public class RailwayPidsScreen extends AbstractContainerScreen<RailwayPidsMenu> {
    private static final int screenWidth = 255;
    private static final int screenHeight = ScenarioEditorPanels.bottomHeight;
    private static final int listWidth = ScenarioEditorPanels.sidebarWidth;
    private static final int rightRows = 8;
    private static final int titleY = 7;
    private static final int searchY = 17;
    private static final int listY = 40;
    private static final int overlaysY = 158;
    private static final int saveY = 175;
    private static final int closeY = 192;
    private static final int rightPagerY = closeY;

    private final List<Integer> watchedPlatformIds = new ArrayList<>();
    private EditBox watchedSearchBox;
    private EditBox availableSearchBox;
    private EditBox directionHeadingBox;
    private String watchedSearch = "";
    private String availableSearch = "";
    private String directionHeading = "";
    private Component directionHeadingLabel;
    private int leftRows = 6;
    private int leftPagerY = saveY - ScenarioEditorPanels.pagerButtonHeight - 3;
    private int watchedPage;
    private int availablePage;
    private boolean stateLoaded;
    private boolean legacyModel;

    public RailwayPidsScreen(RailwayPidsMenu menu, Inventory playerInventory, Component title) {
        super(menu, playerInventory, title);
        imageWidth = screenWidth;
        imageHeight = screenHeight;
        inventoryLabelY = imageHeight + 1000;
        titleLabelY = imageHeight + 1000;
    }

    @Override
    protected void init() {
        super.init();

        int leftListX = leftPos + ScenarioEditorPanels.padding;
        int rightListX = leftListX + listWidth + ScenarioEditorPanels.columnGap;

        watchedSearchBox = addRenderableWidget(new EditBox(font, leftListX, topPos + searchY, listWidth, ScenarioEditorPanels.searchHeight, Component.empty()));
        watchedSearchBox.setMaxLength(64);
        watchedSearchBox.setValue(watchedSearch);
        watchedSearchBox.setResponder(value -> {
            watchedSearch = value;
            watchedPage = 0;
        });
        watchedSearchBox.setHint(Component.translatable("screen.jrm.railway_pids.search"));

        availableSearchBox = addRenderableWidget(new EditBox(font, rightListX, topPos + searchY, listWidth, ScenarioEditorPanels.searchHeight, Component.empty()));
        availableSearchBox.setMaxLength(64);
        availableSearchBox.setValue(availableSearch);
        availableSearchBox.setResponder(value -> {
            availableSearch = value;
            availablePage = 0;
        });
        availableSearchBox.setHint(Component.translatable("screen.jrm.railway_pids.search"));

        Component label = directionHeadingLabel != null ? directionHeadingLabel : Component.empty();
        directionHeadingBox = addRenderableWidget(new EditBox(font, leftListX, topPos + overlaysY, listWidth, ScenarioEditorPanels.actionButtonHeight, label));
        directionHeadingBox.setMaxLength(ObjModelBlockEntity.maxRailwayPidsDirectionHeadingLength);
        directionHeadingBox.setValue(directionHeading);
        directionHeadingBox.setResponder(value -> directionHeading = value);
        directionHeadingBox.setHint(label);
        directionHeadingBox.visible = directionHeadingLabel != null;

        setInitialFocus(watchedSearchBox);
        Services.PLATFORM.sendToServer(new ScenarioMarkersRequestPayload());
        loadStateFromBlockEntity();
    }

    @Override
    public void resize(Minecraft minecraft, int width, int height) {
        String currentWatchedSearch = watchedSearchBox != null ? watchedSearchBox.getValue() : watchedSearch;
        String currentAvailableSearch = availableSearchBox != null ? availableSearchBox.getValue() : availableSearch;
        super.resize(minecraft, width, height);
        watchedSearch = currentWatchedSearch;
        availableSearch = currentAvailableSearch;
        if (watchedSearchBox != null) {
            watchedSearchBox.setValue(currentWatchedSearch);
        }

        if (availableSearchBox != null) {
            availableSearchBox.setValue(currentAvailableSearch);
        }
    }

    @Override
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        if (watchedSearchBox != null && watchedSearchBox.isFocused() && watchedSearchBox.keyPressed(keyCode, scanCode, modifiers)) {
            return true;
        }

        if (availableSearchBox != null && availableSearchBox.isFocused() && availableSearchBox.keyPressed(keyCode, scanCode, modifiers)) {
            return true;
        }

        if (directionHeadingBox.canConsumeInput() && minecraft.options.keyInventory.matches(keyCode, scanCode)) {
            return true;
        }

        return super.keyPressed(keyCode, scanCode, modifiers);
    }

    @Override
    public boolean charTyped(char codePoint, int modifiers) {
        if (watchedSearchBox != null && watchedSearchBox.isFocused() && watchedSearchBox.charTyped(codePoint, modifiers)) {
            return true;
        }

        if (availableSearchBox != null && availableSearchBox.isFocused() && availableSearchBox.charTyped(codePoint, modifiers)) {
            return true;
        }

        return super.charTyped(codePoint, modifiers);
    }

    @Override
    public void render(GuiGraphics guiGraphics, int mouseX, int mouseY, float partialTick) {
        loadStateFromBlockEntity();
        super.render(guiGraphics, mouseX, mouseY, partialTick);
        renderTooltip(guiGraphics, mouseX, mouseY);
    }

    @Override
    protected void renderBg(GuiGraphics guiGraphics, float partialTick, int mouseX, int mouseY) {
        ScenarioEditorPanels.drawNine(guiGraphics, leftPos, topPos, screenWidth, screenHeight, 0, 0, 291, 141, 5);

        int leftListX = leftPos + ScenarioEditorPanels.padding;
        int rightListX = leftListX + listWidth + ScenarioEditorPanels.columnGap;
        List<PlatformOption> watchedOptions = filteredWatchedOptions();
        List<PlatformOption> availableOptions = filteredAvailableOptions();
        List<PlatformOption> visibleWatchedOptions = ScenarioEditorPanels.page(watchedOptions, watchedPage, leftRows);
        List<PlatformOption> visibleAvailableOptions = ScenarioEditorPanels.page(availableOptions, availablePage, rightRows);

        ScenarioEditorPanels.drawCenteredBold(guiGraphics, font, ScenarioEditorPanels.translate("screen.jrm.railway_pids.watched_platforms"), leftListX + listWidth / 2, topPos + titleY, 0xFFFFFFFF);
        ScenarioEditorPanels.drawCenteredBold(guiGraphics, font, ScenarioEditorPanels.translate("screen.jrm.railway_pids.available_platforms"), rightListX + listWidth / 2, topPos + titleY, 0xFFFFFFFF);

        for (int rowIndex = 0; rowIndex < visibleWatchedOptions.size(); rowIndex++) {
            int rowY = topPos + listY + rowIndex * ScenarioEditorPanels.rowHeight;
            boolean hovered = ScenarioEditorPanels.hover(mouseX, mouseY, leftListX, rowY, listWidth, ScenarioEditorPanels.rowHeight);
            ScenarioEditorPanels.drawListRow(guiGraphics, leftListX, rowY, hovered);
            guiGraphics.drawString(font, ScenarioEditorPanels.fit(ScenarioPlatformMarkerClient.platformLabel(visibleWatchedOptions.get(rowIndex)), listWidth - 20, hovered), leftListX + 4, rowY + 5, 0xFFFFFFFF, true);
            if (hovered) {
                guiGraphics.drawString(font, "x", leftListX + listWidth - 11, rowY + 5, 0xFFFFFFFF, true);
            }
        }

        for (int rowIndex = 0; rowIndex < visibleAvailableOptions.size(); rowIndex++) {
            int rowY = topPos + listY + rowIndex * ScenarioEditorPanels.rowHeight;
            boolean hovered = ScenarioEditorPanels.hover(mouseX, mouseY, rightListX, rowY, listWidth, ScenarioEditorPanels.rowHeight);
            ScenarioEditorPanels.drawListRow(guiGraphics, rightListX, rowY, hovered);
            guiGraphics.drawString(font, ScenarioEditorPanels.fit(ScenarioPlatformMarkerClient.platformLabel(visibleAvailableOptions.get(rowIndex)), listWidth - 20, hovered), rightListX + 4, rowY + 5, 0xFFFFFFFF, true);
            if (hovered) {
                guiGraphics.drawString(font, "+", rightListX + listWidth - 12, rowY + 5, 0xFFFFFFFF, true);
            }
        }

        ScenarioEditorPanels.renderPager(guiGraphics, leftListX, topPos + leftPagerY, watchedPage, ScenarioEditorPanels.pages(watchedOptions.size(), leftRows), mouseX, mouseY);
        ScenarioEditorPanels.renderPager(guiGraphics, rightListX, topPos + rightPagerY, availablePage, ScenarioEditorPanels.pages(availableOptions.size(), rightRows), mouseX, mouseY);
        if (legacyModel) {
            ScenarioEditorPanels.renderActionButton(guiGraphics, leftListX, topPos + overlaysY, listWidth, ScenarioEditorPanels.hover(mouseX, mouseY, leftListX, topPos + overlaysY, listWidth, ScenarioEditorPanels.actionButtonHeight), ScenarioEditorPanels.translate("screen.jrm.railway_pids.overlays"));
        }

        ScenarioEditorPanels.renderActionButton(guiGraphics, leftListX, topPos + saveY, listWidth, ScenarioEditorPanels.hover(mouseX, mouseY, leftListX, topPos + saveY, listWidth, ScenarioEditorPanels.actionButtonHeight), ScenarioEditorPanels.translate("screen.jrm.railway_pids.save"));
        ScenarioEditorPanels.renderActionButton(guiGraphics, leftListX, topPos + closeY, listWidth, ScenarioEditorPanels.hover(mouseX, mouseY, leftListX, topPos + closeY, listWidth, ScenarioEditorPanels.actionButtonHeight), ScenarioEditorPanels.translate("screen.jrm.railway_pids.close"));
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (watchedSearchBox != null && watchedSearchBox.mouseClicked(mouseX, mouseY, button)) {
            setFocused(watchedSearchBox);
            return true;
        }

        if (availableSearchBox != null && availableSearchBox.mouseClicked(mouseX, mouseY, button)) {
            setFocused(availableSearchBox);
            return true;
        }

        int leftListX = leftPos + ScenarioEditorPanels.padding;
        int rightListX = leftListX + listWidth + ScenarioEditorPanels.columnGap;
        List<PlatformOption> watchedOptions = ScenarioEditorPanels.page(filteredWatchedOptions(), watchedPage, leftRows);
        List<PlatformOption> availableOptions = ScenarioEditorPanels.page(filteredAvailableOptions(), availablePage, rightRows);

        for (int rowIndex = 0; rowIndex < watchedOptions.size(); rowIndex++) {
            int rowY = topPos + listY + rowIndex * ScenarioEditorPanels.rowHeight;
            if (!ScenarioEditorPanels.hover((int) mouseX, (int) mouseY, leftListX, rowY, listWidth, ScenarioEditorPanels.rowHeight)) {
                continue;
            }

            int watchedPlatformId = watchedOptions.get(rowIndex).markerId();
            watchedPlatformIds.removeIf(markerId -> markerId == watchedPlatformId);
            clampPages();
            return true;
        }

        for (int rowIndex = 0; rowIndex < availableOptions.size(); rowIndex++) {
            int rowY = topPos + listY + rowIndex * ScenarioEditorPanels.rowHeight;
            if (!ScenarioEditorPanels.hover((int) mouseX, (int) mouseY, rightListX, rowY, listWidth, ScenarioEditorPanels.rowHeight)) {
                continue;
            }

            int watchedPlatformId = availableOptions.get(rowIndex).markerId();
            if (!watchedPlatformIds.contains(watchedPlatformId)) {
                watchedPlatformIds.add(watchedPlatformId);
                clampPages();
            }

            return true;
        }

        if (clickPager((int) mouseX, (int) mouseY, leftListX, topPos + leftPagerY, true)) {
            return true;
        }

        if (clickPager((int) mouseX, (int) mouseY, rightListX, topPos + rightPagerY, false)) {
            return true;
        }

        if (legacyModel && ScenarioEditorPanels.hover((int) mouseX, (int) mouseY, leftListX, topPos + overlaysY, listWidth, ScenarioEditorPanels.actionButtonHeight)) {
            if (minecraft != null && minecraft.player != null) {
                minecraft.setScreen(new RailwayPidsOverlayScreen(menu, minecraft.player.getInventory(), Component.translatable("screen.jrm.railway_pids_overlay.title")));
            }

            return true;
        }

        if (ScenarioEditorPanels.hover((int) mouseX, (int) mouseY, leftListX, topPos + saveY, listWidth, ScenarioEditorPanels.actionButtonHeight)) {
            if (stateLoaded) {
                Services.PLATFORM.sendToServer(new RailwayPidsConfigPayload(menu.getBlockPos(), List.copyOf(watchedPlatformIds), directionHeading));
            }

            return true;
        }

        if (ScenarioEditorPanels.hover((int) mouseX, (int) mouseY, leftListX, topPos + closeY, listWidth, ScenarioEditorPanels.actionButtonHeight)) {
            onClose();
            return true;
        }

        return super.mouseClicked(mouseX, mouseY, button);
    }

    private boolean clickPager(int mouseX, int mouseY, int x, int y, boolean watched) {
        int pageCount = watched ? ScenarioEditorPanels.pages(filteredWatchedOptions().size(), leftRows) : ScenarioEditorPanels.pages(filteredAvailableOptions().size(), rightRows);
        if (ScenarioEditorPanels.hover(mouseX, mouseY, x, y, ScenarioEditorPanels.pagerButtonWidth, ScenarioEditorPanels.pagerButtonHeight)) {
            if (watched) {
                watchedPage = Math.max(0, watchedPage - 1);
            } else {
                availablePage = Math.max(0, availablePage - 1);
            }

            return true;
        }

        if (ScenarioEditorPanels.hover(mouseX, mouseY, x + listWidth - ScenarioEditorPanels.pagerButtonWidth, y, ScenarioEditorPanels.pagerButtonWidth, ScenarioEditorPanels.pagerButtonHeight)) {
            if (watched) {
                watchedPage = Math.min(pageCount - 1, watchedPage + 1);
            } else {
                availablePage = Math.min(pageCount - 1, availablePage + 1);
            }

            return true;
        }

        return false;
    }

    private void loadStateFromBlockEntity() {
        if (stateLoaded || minecraft == null || minecraft.level == null) {
            return;
        }

        if (minecraft.level.getBlockEntity(menu.getBlockPos()) instanceof ObjModelBlockEntity blockEntity && blockEntity.isRailwayPids()) {
            watchedPlatformIds.clear();
            watchedPlatformIds.addAll(blockEntity.railwayPidsWatchedPlatformIds());
            directionHeadingBox.setValue(blockEntity.railwayPidsDirectionHeading());
            PidsModel model = PidsModelRegistry.get(blockEntity.railwayPidsModelId());
            legacyModel = model == null || model.script() == null;
            if (!legacyModel && !model.directionHeadingLabel().isEmpty()) {
                directionHeadingLabel = Component.translatable(model.directionHeadingLabel());
                directionHeadingBox.setMessage(directionHeadingLabel);
                directionHeadingBox.setHint(directionHeadingLabel);
            }

            directionHeadingBox.visible = directionHeadingLabel != null;
            if (legacyModel || directionHeadingBox.visible) {
                leftRows = 5;
                leftPagerY = overlaysY - ScenarioEditorPanels.pagerButtonHeight - 3;
            }

            stateLoaded = true;
            clampPages();
        }
    }

    private List<PlatformOption> filteredWatchedOptions() {
        String loweredSearch = watchedSearch.trim().toLowerCase();
        List<PlatformOption> options = new ArrayList<>();
        for (PlatformOption option : ScenarioEditorPanels.filteredSelected(watchedPlatformIds)) {
            String label = ScenarioPlatformMarkerClient.platformLabel(option).toLowerCase();
            if (!loweredSearch.isEmpty() && !label.contains(loweredSearch)) {
                continue;
            }

            options.add(option);
        }

        return options;
    }

    private List<PlatformOption> filteredAvailableOptions() {
        String loweredSearch = availableSearch.trim().toLowerCase();
        List<PlatformOption> options = new ArrayList<>();
        for (PlatformOption option : ScenarioPlatformMarkerClient.platformOptions()) {
            if (watchedPlatformIds.contains(option.markerId())) {
                continue;
            }

            String label = ScenarioPlatformMarkerClient.platformLabel(option).toLowerCase();
            if (!loweredSearch.isEmpty() && !label.contains(loweredSearch)) {
                continue;
            }

            options.add(option);
        }

        return options;
    }

    private void clampPages() {
        watchedPage = Math.clamp(watchedPage, 0, ScenarioEditorPanels.pages(filteredWatchedOptions().size(), leftRows) - 1);
        availablePage = Math.clamp(availablePage, 0, ScenarioEditorPanels.pages(filteredAvailableOptions().size(), rightRows) - 1);
    }
}
