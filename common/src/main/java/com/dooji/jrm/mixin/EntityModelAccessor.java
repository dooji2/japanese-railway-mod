package com.dooji.jrm.mixin;

import net.minecraft.client.model.EntityModel;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(EntityModel.class)
public interface EntityModelAccessor {
    @Accessor("riding")
    void setRiding(boolean riding);
}
