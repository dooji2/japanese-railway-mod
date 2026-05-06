package com.dooji.jrm;

import com.dooji.jrm.train.TrainRegistry;

public class JRMCommon {
    public static void init() {
        TrainRegistry.bootstrap();
    }
}
