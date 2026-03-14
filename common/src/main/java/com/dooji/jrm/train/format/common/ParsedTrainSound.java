package com.dooji.jrm.train.format.common;

import net.minecraft.resources.ResourceLocation;

public record ParsedTrainSound(String section, String soundKey, ResourceLocation file) {}
