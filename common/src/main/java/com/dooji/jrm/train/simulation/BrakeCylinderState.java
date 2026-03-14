package com.dooji.jrm.train.simulation;

import net.minecraft.util.Mth;

public class BrakeCylinderState {
    public enum Mode {
        RELEASE,
        APPLY,
        LAP,
        EMERGENCY
    }

    private Mode mode = Mode.RELEASE;
    private double pressureKpa;
    private double lastBrakePipeKpa = Double.NaN;
    private boolean emergencyLatched;

    public void reset(double initialKpa) {
        pressureKpa = Math.max(0.0, initialKpa);
        lastBrakePipeKpa = Double.NaN;
        mode = Mode.RELEASE;
        emergencyLatched = false;
    }

    public double pressureKpa() {
        return pressureKpa;
    }

    public Mode mode() {
        return mode;
    }
}
