package com.dooji.jrm.client.sound;

import com.dooji.jrm.train.format.common.ParsedTrainSound;
import com.dooji.jrm.train.format.openbve.OpenBveSoundCfgParser;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.ResourceManager;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

public class TrainSoundRegistry {
    private static final Map<ResourceLocation, TrainSoundProfile> profilesByTrain = new HashMap<>();

    public static void clear() {
        profilesByTrain.clear();
    }

    public static TrainSoundProfile get(ResourceLocation trainId) {
        return profilesByTrain.get(trainId);
    }

    public static void load(ResourceManager resourceManager, ResourceLocation trainId, ResourceLocation soundConfigPath) {
        if (soundConfigPath == null) {
            return;
        }

        List<ParsedTrainSound> parsedSounds = OpenBveSoundCfgParser.parse(resourceManager, soundConfigPath);
        if (parsedSounds.isEmpty()) {
            return;
        }

        Map<String, List<ResourceLocation>> sectionLists = new HashMap<>();
        Map<String, Map<String, ResourceLocation>> sectionMaps = new HashMap<>();
        for (ParsedTrainSound sound : parsedSounds) {
            ResourceLocation eventId = OpenBveSoundCfgParser.soundEventId(trainId, sound.section(), sound.soundKey());
            String sectionKey = sound.section().toLowerCase();
            if (isNumericKey(sound.soundKey())) {
                sectionLists.computeIfAbsent(sectionKey, ignored -> new ArrayList<>()).add(eventId);
            } else {
                sectionMaps.computeIfAbsent(sectionKey, ignored -> new LinkedHashMap<>()).put(normalize(sound.soundKey()), eventId);
            }
        }

        TrainSoundProfile profile = new TrainSoundProfile(
                sectionList(sectionLists, "flange"),
                sectionList(sectionLists, "motor"),
                sectionList(sectionLists, "run"),
                sectionList(sectionLists, "switch"),
                sectionList(sectionLists, "ats"),
                sectionMap(sectionMaps, "brake"),
                sectionMap(sectionMaps, "brake handle"),
                sectionMap(sectionMaps, "master controller"),
                sectionMap(sectionMaps, "door"),
                sectionValue(sectionMaps, "horn", "primary"),
                sectionValue(sectionMaps, "others", "noise"),
                sectionMap(sectionMaps, "compressor")
        );
        profilesByTrain.put(trainId, profile);
    }

    private static boolean isNumericKey(String soundKey) {
        for (int i = 0; i < soundKey.length(); i++) {
            if (!Character.isDigit(soundKey.charAt(i))) {
                return false;
            }
        }

        return !soundKey.isEmpty();
    }

    private static String normalize(String soundKey) {
        return soundKey.trim().toLowerCase().replaceAll("\\s+", " ");
    }

    private static List<ResourceLocation> sectionList(Map<String, List<ResourceLocation>> sectionLists, String sectionName) {
        return sectionLists.getOrDefault(sectionName, List.of());
    }

    private static Map<String, ResourceLocation> sectionMap(Map<String, Map<String, ResourceLocation>> sectionMaps, String sectionName) {
        return sectionMaps.getOrDefault(sectionName, Map.of());
    }

    private static ResourceLocation sectionValue(Map<String, Map<String, ResourceLocation>> sectionMaps, String sectionName, String soundKey) {
        Map<String, ResourceLocation> sectionValues = sectionMaps.get(sectionName);
        if (sectionValues == null) {
            return null;
        }
        
        return sectionValues.get(soundKey);
    }
}
