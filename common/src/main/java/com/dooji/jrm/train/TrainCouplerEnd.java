package com.dooji.jrm.train;

public enum TrainCouplerEnd {
    FRONT,
    REAR;

    public TrainCouplerEnd opposite() {
        return this == FRONT ? REAR : FRONT;
    }
}
