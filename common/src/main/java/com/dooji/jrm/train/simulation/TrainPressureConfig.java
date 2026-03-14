package com.dooji.jrm.train.simulation;

public record TrainPressureConfig(double brakeCylinderServiceMaxKpa, double brakeCylinderEmergencyMaxKpa, double mainReservoirMinKpa, double mainReservoirMaxKpa, double brakePipeNormalKpa) {}
