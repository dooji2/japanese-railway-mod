package com.dooji.jrm.scenario;

import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.datafix.DataFixTypes;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.phys.Vec3;

import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.util.Objects;
import java.util.UUID;

public final class ScenarioWorldState extends SavedData {
    private static final String dataName = "jrm_scenario_world";

    private boolean scenarioWorld;
    private boolean enabled;
    private boolean editMode = true;
    private int startSeconds = ScenarioWorldMetadata.defaultStartSeconds;
    private UUID playerConsistId;
    private String title = "";
    private String description = "";
    private Vec3 startSeatPosition;
    private long sessionStartGameTime = Long.MIN_VALUE;
    private long sessionStartTimeMillis = -1L;
    private long sessionStartRealTimeMillis = -1L;

    public static ScenarioWorldState get(ServerLevel level) {
        return level.getDataStorage().computeIfAbsent(new SavedData.Factory<>(ScenarioWorldState::new, ScenarioWorldState::load, DataFixTypes.LEVEL), dataName);
    }

    public static long nowMillis(ServerLevel level) {
        ScenarioWorldState state = get(level);
        return state.scenarioWorld() ? state.currentTimeMillis(level) : System.currentTimeMillis();
    }

    static boolean isEditMode(ServerLevel level) {
        ScenarioWorldState state = get(level);
        return state.scenarioWorld() && state.editMode();
    }

    public static String clockText(long timeMillis) {
        ZonedDateTime time = Instant.ofEpochMilli(timeMillis).atZone(ZoneId.systemDefault());
        return String.format("%02d:%02d", time.getHour(), time.getMinute());
    }

    public boolean scenarioWorld() {
        return scenarioWorld;
    }

    public boolean enabled() {
        return enabled;
    }

    boolean editMode() {
        return editMode;
    }

    public int startSeconds() {
        return startSeconds;
    }

    public UUID playerConsistId() {
        return playerConsistId;
    }

    public String title() {
        return title;
    }

    public String description() {
        return description;
    }

    Vec3 startSeatPosition() {
        return startSeatPosition;
    }

    public void enable(int startSeconds) {
        this.scenarioWorld = true;
        this.enabled = true;
        this.editMode = false;
        this.startSeconds = ScenarioWorldMetadata.normalizeSeconds(startSeconds);
        clearSession();
        setDirty();
    }

    public void disable() {
        this.scenarioWorld = true;
        this.enabled = false;
        this.editMode = true;
        clearSession();
        setDirty();
    }

    public void clearScenarioWorld() {
        if (!scenarioWorld && !enabled && !editMode) {
            return;
        }

        scenarioWorld = false;
        enabled = false;
        editMode = false;
        clearSession();
        setDirty();
    }

    void setEditMode(boolean editMode) {
        if (this.editMode == editMode) {
            return;
        }

        this.editMode = editMode;
        setDirty();
    }

    public void setStartSeconds(int startSeconds) {
        int normalizedStartSeconds = ScenarioWorldMetadata.normalizeSeconds(startSeconds);
        if (this.startSeconds == normalizedStartSeconds) {
            return;
        }

        this.startSeconds = normalizedStartSeconds;
        clearSession();
        setDirty();
    }

    public void setPlayerConsistId(UUID playerConsistId) {
        if (Objects.equals(this.playerConsistId, playerConsistId)) {
            return;
        }

        this.playerConsistId = playerConsistId;
        startSeatPosition = null;
        setDirty();
    }

    public void setStartSeatPosition(Vec3 startSeatPosition) {
        this.startSeatPosition = startSeatPosition;
        setDirty();
    }

    void applyMetadata(ScenarioWorldMetadata.Metadata metadata) {
        scenarioWorld = true;
        enabled = metadata.playEnabled();
        editMode = !enabled;
        startSeconds = ScenarioWorldMetadata.normalizeSeconds(metadata.startSeconds());
        title = ScenarioWorldMetadata.normalizeText(metadata.title(), 64);
        description = ScenarioWorldMetadata.normalizeText(metadata.description(), 240);
        clearSession();
        setDirty();
    }

    public void resetSession(ServerLevel level) {
        sessionStartGameTime = level.getGameTime();
        sessionStartTimeMillis = startTimeMillis(startSeconds);
        sessionStartRealTimeMillis = System.currentTimeMillis();
        setDirty();
    }

    boolean hasSession() {
        return sessionStartGameTime != Long.MIN_VALUE && sessionStartTimeMillis >= 0L && sessionStartRealTimeMillis >= 0L;
    }

    private long currentTimeMillis(ServerLevel level) {
        if (!enabled || editMode) {
            return startTimeMillis(startSeconds);
        }

        if (!hasSession()) {
            resetSession(level);
        }

        long elapsedMillis = Math.max(0L, System.currentTimeMillis() - sessionStartRealTimeMillis);
        return sessionStartTimeMillis + elapsedMillis;
    }

    long minecraftDayTime(ServerLevel level) {
        ZonedDateTime time = Instant.ofEpochMilli(currentTimeMillis(level)).atZone(ZoneId.systemDefault());
        long millisOfDay = time.toLocalTime().toSecondOfDay() * 1000L + time.getNano() / 1_000_000L;
        long dayTicks = millisOfDay * 24_000L / 86_400_000L;
        return Math.floorMod(dayTicks - 6_000L, 24_000L);
    }

    @Override
    public CompoundTag save(CompoundTag tag, HolderLookup.Provider provider) {
        tag.putBoolean("ScenarioWorld", scenarioWorld);
        tag.putBoolean("Enabled", enabled);
        tag.putBoolean("EditMode", editMode);
        tag.putInt("StartSeconds", startSeconds);
        tag.putString("Title", title);
        tag.putString("Description", description);
        tag.putLong("SessionStartGameTime", sessionStartGameTime);
        tag.putLong("SessionStartTimeMillis", sessionStartTimeMillis);
        tag.putLong("SessionStartRealTimeMillis", sessionStartRealTimeMillis);
        if (playerConsistId != null) {
            tag.putUUID("PlayerConsistId", playerConsistId);
        }
        if (startSeatPosition != null) {
            tag.putDouble("StartSeatX", startSeatPosition.x);
            tag.putDouble("StartSeatY", startSeatPosition.y);
            tag.putDouble("StartSeatZ", startSeatPosition.z);
        }

        return tag;
    }

    private static ScenarioWorldState load(CompoundTag tag, HolderLookup.Provider provider) {
        ScenarioWorldState state = new ScenarioWorldState();
        state.scenarioWorld = tag.getBoolean("ScenarioWorld");
        state.enabled = tag.getBoolean("Enabled");
        state.editMode = tag.getBoolean("EditMode");
        state.startSeconds = ScenarioWorldMetadata.normalizeSeconds(tag.getInt("StartSeconds"));
        state.title = ScenarioWorldMetadata.normalizeText(tag.getString("Title"), 64);
        state.description = ScenarioWorldMetadata.normalizeText(tag.getString("Description"), 240);
        state.sessionStartGameTime = tag.getLong("SessionStartGameTime");
        state.sessionStartTimeMillis = tag.getLong("SessionStartTimeMillis");
        state.sessionStartRealTimeMillis = tag.getLong("SessionStartRealTimeMillis");
        if (tag.hasUUID("PlayerConsistId")) {
            state.playerConsistId = tag.getUUID("PlayerConsistId");
        }
        state.startSeatPosition = new Vec3(tag.getDouble("StartSeatX"), tag.getDouble("StartSeatY"), tag.getDouble("StartSeatZ"));

        return state;
    }

    private void clearSession() {
        sessionStartGameTime = Long.MIN_VALUE;
        sessionStartTimeMillis = -1L;
        sessionStartRealTimeMillis = -1L;
    }

    private static long startTimeMillis(int seconds) {
        int normalizedSeconds = ScenarioWorldMetadata.normalizeSeconds(seconds);
        ZoneId zoneId = ZoneId.systemDefault();
        LocalDate date = LocalDate.now(zoneId);
        LocalTime time = LocalTime.of(normalizedSeconds / 3600, normalizedSeconds / 60 % 60, normalizedSeconds % 60);
        return LocalDateTime.of(date, time).atZone(zoneId).toInstant().toEpochMilli();
    }
}
