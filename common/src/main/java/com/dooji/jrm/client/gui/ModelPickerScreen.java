package com.dooji.jrm.client.gui;

import com.dooji.jrm.Constants;
import com.dooji.jrm.client.model.GantryModelRegistry;
import com.dooji.jrm.client.model.PidsModelRegistry;
import com.dooji.jrm.client.model.RailModelRegistry;
import com.dooji.jrm.client.model.TracksideModelRegistry;
import com.dooji.jrm.client.model.TrainModelRegistry;
import com.dooji.jrm.client.scenario.ScenarioEditorClient;
import com.dooji.jrm.entity.TrainEntity;
import com.dooji.jrm.network.ApplyModelOptionPayload;
import com.dooji.jrm.network.OpenModelPickerScreenPayload;
import com.dooji.jrm.obj.ObjModelBlockEntity;
import com.dooji.jrm.platform.Services;
import com.dooji.jrm.rail.RailClientSegmentCache;
import com.dooji.jrm.rail.RailConfig;
import com.dooji.jrm.rail.RailNetworkRegistry;
import com.dooji.jrm.rail.RailNodeBlockEntity;
import com.dooji.jrm.rail.block.DirectionalSpeedLimitSignBlockEntity;
import com.dooji.jrm.train.TrainDefinition;
import com.dooji.jrm.train.TrainRegistry;
import com.dooji.jrm.train.TrainRuntimeProfile;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.Resource;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BlockEntity;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

public class ModelPickerScreen extends Screen {
    private static final ResourceLocation modelPickerTexture = ResourceLocation.fromNamespaceAndPath(Constants.MOD_ID, "textures/gui/model_picker_base.png");
    private static final Map<ResourceLocation, String> descriptionCache = new HashMap<>();
    private List<ModelOption> modelOptions = List.of();
    private final OpenModelPickerScreenPayload payload;
    private ResourceLocation activeModelId;
    private boolean electrified;
    private EditBox cantInput;
    private double scrollbarDragOffset = -1.0;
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
            Boolean clientElectrified = RailClientSegmentCache.getElectrified(this.minecraft.level, payload.railSegment());
            electrified = clientElectrified != null ? clientElectrified : RailNetworkRegistry.get(this.minecraft.level).isElectrified(payload.railSegment());
            int guiTop = (this.height - 125) / 2;
            addRenderableWidget(Button.builder(Component.translatable(electrified ? "screen.jrm.model_picker.electrified_on" : "screen.jrm.model_picker.electrified_off"), button -> {
                electrified = !electrified;
                button.setMessage(Component.translatable(electrified ? "screen.jrm.model_picker.electrified_on" : "screen.jrm.model_picker.electrified_off"));
            }).bounds(this.width / 2 - 107, guiTop + 129, 105, 20).build());
            cantInput = new EditBox(font, this.width / 2 + 2, guiTop + 129, 105, 20, Component.empty());
            cantInput.setMaxLength(4);
            cantInput.setFilter(value -> value.matches("-?\\d{0,3}"));
            cantInput.setValue(Integer.toString((int) Math.round(RailNodeBlockEntity.getSegmentCant(this.minecraft.level, payload.railSegment()).target())));
            addRenderableWidget(cantInput);
        } else if (payload.targetType() == OpenModelPickerScreenPayload.TargetType.GANTRY) {
            modelOptions = GantryModelRegistry.listOptions().stream()
                    .map(option -> new ModelOption(option.modelId(), option.icon(), option.details(), option.descriptionText()))
                    .toList();
            activeModelId = ScenarioEditorClient.activeGantryModelId();
        } else if (payload.targetType() == OpenModelPickerScreenPayload.TargetType.PIDS) {
            modelOptions = PidsModelRegistry.listOptions().stream()
                    .map(option -> new ModelOption(option.modelId(), option.icon(), option.details(), option.descriptionText()))
                    .toList();
            if (this.minecraft.level.getBlockEntity(payload.blockPos()) instanceof ObjModelBlockEntity blockEntity) {
                activeModelId = blockEntity.railwayPidsModelId();
            }
        } else if (payload.targetType() == OpenModelPickerScreenPayload.TargetType.TRACKSIDE) {
            ResourceLocation blockId = BuiltInRegistries.BLOCK.getKey(this.minecraft.level.getBlockState(payload.blockPos()).getBlock());
            modelOptions = TracksideModelRegistry.listOptions(blockId).stream()
                    .map(option -> new ModelOption(option.modelId(), option.icon(), option.details(), option.descriptionText()))
                    .toList();

            BlockEntity blockEntity = this.minecraft.level.getBlockEntity(payload.blockPos());
            if (blockEntity instanceof DirectionalSpeedLimitSignBlockEntity sign) {
                activeModelId = sign.tracksideModelId();
            } else if (blockEntity instanceof ObjModelBlockEntity obj) {
                activeModelId = obj.tracksideModelId();
            }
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
        super.render(guiGraphics, mouseX, mouseY, partialTick);
        int guiLeft = (this.width - 285) / 2;
        int guiTop = (this.height - 125) / 2;
        guiGraphics.blit(modelPickerTexture, guiLeft, guiTop, 0, 0, 285, 125, 320, 320);

        clampScrollOffset();

        guiGraphics.enableScissor(guiLeft + 7, guiTop + 7, guiLeft + 150, guiTop + 118);
        for (int i = scrollOffset; i < scrollOffset + 3 && i < modelOptions.size(); i++) {
            renderButton(guiGraphics, guiLeft, guiTop, mouseX, mouseY, i - scrollOffset, modelOptions.get(i), modelOptions.get(i).modelId().equals(activeModelId));
        }
        guiGraphics.disableScissor();

        if (modelOptions.size() > 3) {
            renderScrollbar(guiGraphics, guiLeft, guiTop);
        }

        renderDescription(guiGraphics, guiLeft, guiTop, mouseX, mouseY);
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        int guiLeft = (this.width - 285) / 2;
        int guiTop = (this.height - 125) / 2;

        if (button == 0 && modelOptions.size() > 3 && mouseX >= guiLeft + 152 && mouseX < guiLeft + 162
                && mouseY >= guiTop + 7 && mouseY < guiTop + 118) {
            int handleHeight = scrollbarHandleHeight();
            int handleY = scrollbarHandleY(guiTop, handleHeight);
            scrollbarDragOffset = mouseY >= handleY && mouseY < handleY + handleHeight ? mouseY - handleY : handleHeight / 2.0;
            updateScrollbar(mouseY);
            return true;
        }

        for (int i = scrollOffset; i < scrollOffset + 3 && i < modelOptions.size(); i++) {
            int index = i - scrollOffset;
            int x = guiLeft + 7;
            int y = guiTop + 7 + (37 * index);

            boolean isHovered = (mouseX >= x && mouseX < x + 143) && (mouseY >= y && mouseY < y + 37);
            if (isHovered) {
                activeModelId = modelOptions.get(i).modelId();
                return true;
            }
        }

        return super.mouseClicked(mouseX, mouseY, button);
    }

    @Override
    public boolean mouseDragged(double mouseX, double mouseY, int button, double dragX, double dragY) {
        if (button == 0 && scrollbarDragOffset >= 0.0) {
            updateScrollbar(mouseY);
            return true;
        }

        return super.mouseDragged(mouseX, mouseY, button, dragX, dragY);
    }

    @Override
    public boolean mouseReleased(double mouseX, double mouseY, int button) {
        if (button == 0 && scrollbarDragOffset >= 0.0) {
            scrollbarDragOffset = -1.0;
            return true;
        }

        return super.mouseReleased(mouseX, mouseY, button);
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
        if (scrollY > 0) {
            scrollOffset--;
            clampScrollOffset();
            return true;
        }

        if (scrollY < 0) {
            scrollOffset++;
            clampScrollOffset();
            return true;
        }

        return super.mouseScrolled(mouseX, mouseY, scrollX, scrollY);
    }

    private void clampScrollOffset() {
        int maxOffset = Math.max(0, modelOptions.size() - 3);
        scrollOffset = Math.clamp(scrollOffset, 0, maxOffset);
    }

    private void renderButton(
            GuiGraphics guiGraphics, int guiLeft, int guiTop, int mouseX,
            int mouseY, int index, ModelOption option, boolean isActive
    ) {
        int x = guiLeft + 7;
        int y = guiTop + 7 + (37 * index);

        int iconX = x + 4;
        int iconY = y + 4;
        int detailsX = iconX + 29 + 1;

        boolean isHovered = (mouseX >= x && mouseX < x + 143) && (mouseY >= y && mouseY < y + 37);
        if (isActive) {
            guiGraphics.blit(modelPickerTexture, x, y, 0, 162, 143, 37, 320, 320);
        } else if (isHovered) {
            guiGraphics.blit(modelPickerTexture, x, y, 143, 125, 143, 37, 320, 320);
        } else {
            guiGraphics.blit(modelPickerTexture, x, y, 0, 125, 143, 37, 320, 320);
        }

        if (option.icon() == null) {
            guiGraphics.renderItem(new ItemStack(BuiltInRegistries.BLOCK.get(option.modelId())), iconX + 6, iconY + 6);
            guiGraphics.drawString(font, Component.translatable("screen.jrm.model_picker.default"), detailsX + 3, iconY + 10, 0xFFFFFFFF, true);
            return;
        }

        guiGraphics.blit(option.icon(), iconX, iconY, 0, 0, 29, 29, 29, 29);
        guiGraphics.blit(option.details(), detailsX, iconY, 0, 0, 105, 29, 105, 29);
    }

    private void renderDescription(GuiGraphics guiGraphics, int guiLeft, int guiTop, int mouseX, int mouseY) {
        ModelOption activeOption = null;
        for (int i = scrollOffset; i < scrollOffset + 3 && i < modelOptions.size(); i++) {
            int index = i - scrollOffset;
            int x = guiLeft + 7;
            int y = guiTop + 7 + (37 * index);

            if ((mouseX >= x && mouseX < x + 143) && (mouseY >= y && mouseY < y + 37)) {
                activeOption = modelOptions.get(i);
                break;
            }
        }

        if (activeOption == null) {
            for (ModelOption option : modelOptions) {
                if (option.modelId().equals(activeModelId)) {
                    activeOption = option;
                    break;
                }
            }
        }

        if (activeOption == null) {
            return;
        }

        String description = description(activeOption.descriptionText());
        Component descriptionText = description.isBlank() ? Component.translatable("screen.jrm.model_picker.no_description") : Component.literal(description);
        List<FormattedCharSequence> lines = this.font.split(descriptionText, 108);
        for (int i = 0; i < lines.size() && i < 8; i++) {
            guiGraphics.drawString(this.font, lines.get(i), guiLeft + 168, guiTop + 9 + (i * 10), 0xFFFFFF, true);
        }
    }

    private String description(ResourceLocation resourceId) {
        if (resourceId == null) {
            return "";
        }

        return descriptionCache.computeIfAbsent(resourceId, id -> {
            Resource resource = Minecraft.getInstance().getResourceManager().getResource(id).orElse(null);
            if (resource == null) {
                return "";
            }

            try (BufferedReader reader = new BufferedReader(new InputStreamReader(resource.open(), StandardCharsets.UTF_8))) {
                StringBuilder text = new StringBuilder();
                String line;
                while ((line = reader.readLine()) != null) {
                    if (!text.isEmpty()) {
                        text.append('\n');
                    }

                    text.append(line);
                }

                return text.toString();
            } catch (IOException ignored) {
                return "";
            }
        });
    }

    private int scrollbarHandleHeight() {
        return Math.max(3, (int) Math.round(111 * (3 / (double) modelOptions.size())));
    }

    private int scrollbarHandleY(int guiTop, int handleHeight) {
        return guiTop + 7 + (int) Math.round((scrollOffset / (double) (modelOptions.size() - 3)) * (111 - handleHeight));
    }

    private void updateScrollbar(double mouseY) {
        int guiTop = (this.height - 125) / 2;
        int maxOffset = modelOptions.size() - 3;
        int travel = 111 - scrollbarHandleHeight();
        scrollOffset = Math.clamp((int) Math.round((mouseY - guiTop - 7 - scrollbarDragOffset) / travel * maxOffset), 0, maxOffset);
    }

    private void renderScrollbar(GuiGraphics guiGraphics, int guiLeft, int guiTop) {
        int trackX = guiLeft + 152;
        int handleHeight = scrollbarHandleHeight();
        int handleY = scrollbarHandleY(guiTop, handleHeight);

        guiGraphics.blit(modelPickerTexture, trackX, handleY, 284, 0, 10, 1, 320, 320);
        for (int pixelOffset = 0; pixelOffset < handleHeight - 2; pixelOffset++) {
            guiGraphics.blit(modelPickerTexture, trackX, handleY + 1 + pixelOffset, 284, 1, 10, 1, 320, 320);
        }
        
        guiGraphics.blit(modelPickerTexture, trackX, handleY + handleHeight - 1, 284, 2, 10, 1, 320, 320);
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
            double gauge = railModel != null ? railModel.gauge() : RailConfig.defaultGauge();
            String cantValue = cantInput.getValue();
            int cant = cantValue.isEmpty() || cantValue.equals("-") ? 0 : Integer.parseInt(cantValue);
            Services.PLATFORM.sendToServer(ApplyModelOptionPayload.forRail(payload.railSegment(), activeModelId, railHeight, gauge, electrified, cant));
        } else if (payload.targetType() == OpenModelPickerScreenPayload.TargetType.GANTRY) {
            ScenarioEditorClient.startGantryMarkerMode(this.minecraft, activeModelId);
        } else if (payload.targetType() == OpenModelPickerScreenPayload.TargetType.PIDS) {
            Services.PLATFORM.sendToServer(ApplyModelOptionPayload.forPids(payload.blockPos(), activeModelId));
        } else if (payload.targetType() == OpenModelPickerScreenPayload.TargetType.TRACKSIDE) {
            Services.PLATFORM.sendToServer(ApplyModelOptionPayload.forTrackside(payload.blockPos(), activeModelId));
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
