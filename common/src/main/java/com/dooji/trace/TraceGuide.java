package com.dooji.trace;

import net.minecraft.network.chat.Component;

import java.util.function.Supplier;

public record TraceGuide(Component title, Component description, Supplier<? extends TraceScene> sceneFactory) {
}
