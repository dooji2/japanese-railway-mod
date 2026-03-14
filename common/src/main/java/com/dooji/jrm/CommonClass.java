package com.dooji.jrm;

import com.dooji.jrm.train.TrainRegistry;

public class CommonClass {
    public static void init() {
        TrainRegistry.bootstrap();
    }
}
