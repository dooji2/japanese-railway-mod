package com.dooji.jrm.client.sound;

import net.minecraft.resources.ResourceLocation;

import java.util.List;
import java.util.Map;

public record TrainSoundProfile(
        List<ResourceLocation> flange, List<ResourceLocation> motor, Map<Integer, ResourceLocation> motorIndexed, List<ResourceLocation> run, List<ResourceLocation> switches,
        List<ResourceLocation> ats, Map<String, ResourceLocation> brake, Map<String, ResourceLocation> brakeHandle, Map<String, ResourceLocation> masterController,
        Map<String, ResourceLocation> door, ResourceLocation hornPrimary, ResourceLocation noise, Map<String, ResourceLocation> compressor
) {}
