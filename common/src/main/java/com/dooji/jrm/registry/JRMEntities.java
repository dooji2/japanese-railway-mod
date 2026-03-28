package com.dooji.jrm.registry;

import com.dooji.jrm.entity.TrainBogieEntity;
import com.dooji.jrm.entity.TrainDriverEntity;
import com.dooji.jrm.entity.TrainEntity;
import com.dooji.jrm.entity.TrainSeatEntity;
import net.minecraft.world.entity.EntityType;

public class JRMEntities {
    public static EntityType<TrainEntity> train;
    public static EntityType<TrainBogieEntity> trainBogie;
    public static EntityType<TrainSeatEntity> trainSeat;
    public static EntityType<TrainDriverEntity> trainDriver;

    public static void setTrain(EntityType<TrainEntity> type) {
        train = type;
    }

    public static void setTrainBogie(EntityType<TrainBogieEntity> type) {
        trainBogie = type;
    }

    public static void setTrainSeat(EntityType<TrainSeatEntity> type) {
        trainSeat = type;
    }

    public static void setTrainDriver(EntityType<TrainDriverEntity> type) {
        trainDriver = type;
    }
}
