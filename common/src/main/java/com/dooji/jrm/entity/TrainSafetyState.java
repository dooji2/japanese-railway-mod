package com.dooji.jrm.entity;

import java.util.EnumSet;

public final class TrainSafetyState {
    private final TrainEntity train;
    private final EnumSet<EmergencyBrakeSource> emergencyBrakeSources = EnumSet.noneOf(EmergencyBrakeSource.class);

    public TrainSafetyState(TrainEntity train) {
        this.train = train;
    }

    public boolean isEmergencyBrakeActive() {
        return train.data().get(TrainEntityDataKeys.dataEmergencyBrakeActive);
    }

    public EnumSet<EmergencyBrakeSource> emergencyBrakeSources() {
        return EnumSet.copyOf(emergencyBrakeSources);
    }

    public void setEmergencyBrakeSources(EnumSet<EmergencyBrakeSource> sources) {
        emergencyBrakeSources.clear();
        emergencyBrakeSources.addAll(sources);
        sync();
    }

    public void requestEmergencyBrake(EmergencyBrakeSource source) {
        emergencyBrakeSources.add(source);
        sync();
    }

    public void releaseEmergencyBrake(EmergencyBrakeSource source) {
        emergencyBrakeSources.remove(source);
        sync();
    }

    private void sync() {
        if (!train.level().isClientSide) {
            train.data().set(TrainEntityDataKeys.dataEmergencyBrakeActive, !emergencyBrakeSources.isEmpty());
        }
    }

    public enum EmergencyBrakeSource {
        ATS,
        SCRIPT
    }
}
