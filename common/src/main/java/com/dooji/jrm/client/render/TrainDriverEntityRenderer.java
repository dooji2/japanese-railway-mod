package com.dooji.jrm.client.render;

import com.dooji.jrm.Constants;
import com.dooji.jrm.entity.TrainDriverEntity;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.model.geom.ModelLayers;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.HumanoidMobRenderer;
import net.minecraft.resources.ResourceLocation;

public class TrainDriverEntityRenderer extends HumanoidMobRenderer<TrainDriverEntity, PlayerModel<TrainDriverEntity>> {
    public static final ResourceLocation texture = ResourceLocation.fromNamespaceAndPath(Constants.MOD_ID, "textures/entity/train_driver.png");

    public TrainDriverEntityRenderer(EntityRendererProvider.Context context) {
        super(context, new PlayerModel<>(context.bakeLayer(ModelLayers.PLAYER), false), 0.0f);
    }

    @Override
    public ResourceLocation getTextureLocation(TrainDriverEntity entity) {
        return texture;
    }
}
