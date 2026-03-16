package com.dooji.jrm.client.gui;

import com.dooji.jrm.Constants;
import com.dooji.jrm.client.model.RailModelRegistry;
import com.dooji.jrm.client.model.TrainModelRegistry;
import com.dooji.jrm.entity.TrainEntity;
import com.dooji.jrm.network.ApplyModelOptionPayload;
import com.dooji.jrm.network.OpenModelPickerScreenPayload;
import com.dooji.jrm.platform.Services;
import com.dooji.jrm.rail.RailNodeBlockEntity;
import com.dooji.jrm.train.TrainDefinition;
import com.dooji.jrm.train.TrainRegistry;
import com.dooji.jrm.train.TrainRuntimeProfile;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;

import java.util.List;

public class ModelPickerScreen extends Screen {
    private static final ResourceLocation modelPickerTexture = ResourceLocation.fromNamespaceAndPath(Constants.MOD_ID, "textures/gui/model_picker_base.png");
    private List<ModelOption> modelOptions = List.of();
    private final OpenModelPickerScreenPayload payload;
    private ResourceLocation activeModelId;
    private int scrollOffset = 0;

    public ModelPickerScreen(OpenModelPickerScreenPayload payload) {
        super(Component.empty());
        this.payload = payload;
    }

    @Override
    protected void init() {
        if (payload.targetType() == OpenModelPickerScreenPayload.TargetType.RAIL_SEGMENT) {
            modelOptions = RailModelRegistry.listOptions().stream()
                    .map(option -> new ModelOption(option.modelId(), option.icon(), option.details(), option.descriptionText()))
                    .toList();
            activeModelId = RailNodeBlockEntity.getSegmentModelId(this.minecraft.level, payload.railSegment());
        } else {
            modelOptions = TrainModelRegistry.listOptions().stream()
                    .map(option -> new ModelOption(option.modelId(), option.icon(), option.details(), option.descriptionText()))
                    .toList();
            if (this.minecraft != null && this.minecraft.level != null && this.minecraft.level.getEntity(payload.trainEntityId()) instanceof TrainEntity train) {
                activeModelId = train.getTrainType();
            }
        }

        if (activeModelId == null && !modelOptions.isEmpty()) {
            activeModelId = modelOptions.get(0).modelId();
        }
    }

    @Override
    public void render(GuiGraphics guiGraphics, int mouseX, int mouseY, float partialTick) {
        this.renderBackground(guiGraphics, mouseX, mouseY, partialTick);

        int guiLeft = (this.width - 285) / 2;
        int guiTop = (this.height - 169) / 2;
        guiGraphics.blit(modelPickerTexture, guiLeft, guiTop, 0, 0, 285, 169, 320, 320);

        int maxOffset = Math.max(0, modelOptions.size() - 3);
        scrollOffset = Math.clamp(scrollOffset, 0, maxOffset);

        guiGraphics.enableScissor(guiLeft + 7, guiTop + 29, guiLeft + 149, guiTop + 139);
        for (int i = scrollOffset; i < scrollOffset + 3 && i < modelOptions.size(); i++) {
            renderButton(guiGraphics, guiLeft, guiTop, mouseX, mouseY, i - scrollOffset, modelOptions.get(i), modelOptions.get(i).modelId().equals(activeModelId));
        }
        guiGraphics.disableScissor();

        if (modelOptions.size() > 3) {
            renderScrollbar(guiGraphics, guiLeft, guiTop);
        }
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        int guiLeft = (this.width - 285) / 2;
        int guiTop = (this.height - 169) / 2;

        for (int i = scrollOffset; i < scrollOffset + 3 && i < modelOptions.size(); i++) {
            int index = i - scrollOffset;
            int x = guiLeft + 7;
            int y = guiTop + 29 + (37 * index);

            boolean isHovered = (mouseX >= x && mouseX < x + 143) && (mouseY >= y && mouseY < y + 37);
            if (isHovered) {
                activeModelId = modelOptions.get(i).modelId();
                return true;
            }
        }

        return super.mouseClicked(mouseX, mouseY, button);
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
        if (scrollY > 0) {
            scrollOffset -= 1;
            int maxOffset = Math.max(0, modelOptions.size() - 3);
            scrollOffset = Math.clamp(scrollOffset, 0, maxOffset);
            return true;
        }

        if (scrollY < 0) {
            scrollOffset += 1;
            int maxOffset = Math.max(0, modelOptions.size() - 3);
            scrollOffset = Math.clamp(scrollOffset, 0, maxOffset);
            return true;
        }

        return super.mouseScrolled(mouseX, mouseY, scrollX, scrollY);
    }

    private void renderButton(
            GuiGraphics guiGraphics, int guiLeft, int guiTop, int mouseX,
            int mouseY, int index, ModelOption option, boolean isActive
    ) {
        int x = guiLeft + 7;
        int y = guiTop + 29 + (37 * index);

        int iconX = x + 4;
        int iconY = y + 4;
        int detailsX = iconX + 29 + 1;

        boolean isHovered = (mouseX >= x && mouseX < x + 143) && (mouseY >= y && mouseY < y + 37);
        if (isActive) {
            guiGraphics.blit(modelPickerTexture, x, y, 0, 206, 143, 37, 320, 320);
        } else if (isHovered) {
            guiGraphics.blit(modelPickerTexture, x, y, 143, 169, 143, 37, 320, 320);
        } else {
            guiGraphics.blit(modelPickerTexture, x, y, 0, 169, 143, 37, 320, 320);
        }

        guiGraphics.blit(option.icon(), iconX, iconY, 0, 0, 29, 29, 29, 29);
        guiGraphics.blit(option.details(), detailsX, iconY, 0, 0, 105, 29, 105, 29);
    }

    private void renderScrollbar(GuiGraphics guiGraphics, int guiLeft, int guiTop) {
        int total = modelOptions.size();
        if (total <= 3) {
            return;
        }

        int trackX = guiLeft + 153;
        int trackY = guiTop + 29;
        int trackHeight = 111;

        int handleHeight = Math.max(3, (int) Math.round(trackHeight * (3 / (double) total)));
        int maxOffset = Math.max(0, total - 3);
        int travel = trackHeight - handleHeight;
        int handleY = trackY + (maxOffset == 0 ? 0 : (int) Math.round((scrollOffset / (double) maxOffset) * travel));

        guiGraphics.blit(modelPickerTexture, trackX, handleY, 285, 0, 9, 1, 320, 320);
        for (int pixelOffset = 0; pixelOffset < handleHeight - 2; pixelOffset++) {
            guiGraphics.blit(modelPickerTexture, trackX, handleY + 1 + pixelOffset, 285, 1, 9, 1, 320, 320);
        }
        
        guiGraphics.blit(modelPickerTexture, trackX, handleY + handleHeight - 1, 285, 2, 9, 1, 320, 320);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    @Override
    public void onClose() {
        if (payload.targetType() == OpenModelPickerScreenPayload.TargetType.RAIL_SEGMENT) {
            RailModelRegistry.RailModel railModel = RailModelRegistry.get(activeModelId);
            double railHeight = railModel != null ? railModel.railHeight() : 0.0;
            Services.PLATFORM.sendToServer(ApplyModelOptionPayload.forRail(payload.railSegment(), activeModelId, railHeight));
        } else {
            CompoundTag runtimeProfile = null;
            double couplerFrontOffset = Double.NaN;
            double couplerRearOffset = Double.NaN;
            TrainDefinition selectedDefinition = activeModelId != null ? TrainRegistry.get(activeModelId) : null;
            if (selectedDefinition == null && this.minecraft != null && this.minecraft.level != null && this.minecraft.level.getEntity(payload.trainEntityId()) instanceof TrainEntity train) {
                selectedDefinition = train.getDefinition();
            }

            if (selectedDefinition != null) {
                runtimeProfile = TrainRuntimeProfile.save(selectedDefinition);
                couplerFrontOffset = selectedDefinition.couplerFrontOffset();
                couplerRearOffset = selectedDefinition.couplerRearOffset();
            }

            Services.PLATFORM.sendToServer(ApplyModelOptionPayload.forTrainEntity(payload.trainEntityId(), activeModelId, runtimeProfile, couplerFrontOffset, couplerRearOffset));
        }

        super.onClose();
    }

    private record ModelOption(ResourceLocation modelId, ResourceLocation icon, ResourceLocation details, ResourceLocation descriptionText) {}
}
