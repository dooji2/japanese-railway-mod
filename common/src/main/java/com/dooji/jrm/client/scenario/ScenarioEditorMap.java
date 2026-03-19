package com.dooji.jrm.client.scenario;

public class ScenarioEditorMap {
    private static boolean rendering;

    public static void toggleRendering() {
        rendering = !rendering;
    }

    public static boolean isRendering() {
        return rendering;
    }
}
