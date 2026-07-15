package com.dooji.trace;

import net.minecraft.network.chat.Component;

import java.util.List;

public record TraceCategory(Component title, Component description, List<TraceGuide> guides) {
}
