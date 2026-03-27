package com.dooji.jrm.train;

import com.dooji.jrm.Constants;
import com.dooji.jrm.train.door.TrainDoorConfig;
import com.dooji.jrm.train.safety.ats.TrainAtsType;
import com.dooji.jrm.train.seat.TrainSeatDefinition;
import com.dooji.jrm.train.seat.TrainSeatFacing;
import com.dooji.jrm.train.seat.TrainSeatType;
import com.dooji.jrm.train.simulation.BrakeSystemType;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.resources.ResourceLocation;

public class TrainRegistry {
    public static final ResourceLocation defaultId = ResourceLocation.fromNamespaceAndPath(Constants.MOD_ID, "jnr_101_car");
    private static final Map<ResourceLocation, TrainDefinition> types = new LinkedHashMap<>();

    public static void bootstrap() {
        ensureDefault();
    }

    public static void clear() {
        types.clear();
    }

    public static boolean isEmpty() {
        return types.isEmpty();
    }

    public static void ensureDefault() {
        if (!types.isEmpty()) {
            return;
        }

        register(defaultId, new TrainDefinition(
                defaultId, 15.0, 2.25, 2.25,
                19.5f, 2.8f, 2.75247f, 2.19535f,
                2.0f, 0.625796f, 0.625796f, 0.0625f,
                100.0, 2.0, 30.6, 3.0,
                3.5, 5, 5, 0.0025,
                1.1, null, null, null,
                null, List.of(),
                ResourceLocation.fromNamespaceAndPath(Constants.MOD_ID, "trains/jnr_101/sound.cfg"),
                new TrainDoorConfig(0.0, 0.0, 0.0, 0.0, 0.0, List.of()),
                defaultSeats(), List.of(), List.of(), 19.5,
                30600.0, 9.75, -9.75, 0.0,
                1.0, 0.0, BrakeSystemType.EP_STRAIGHT_AIR, 0.03,
                0.25, 5.0e-4, 5.0e-4, 1.0e-3,
                0.7, 50.0, 300.0, 5.0,
                TrainAtsType.ATS_P, null, null, null,
                0.0, 0.0
        ));
    }

    public static void register(ResourceLocation trainId, TrainDefinition trainDefinition) {
        types.put(trainId, trainDefinition);
    }

    public static TrainDefinition get(ResourceLocation trainId) {
        bootstrap();
        TrainDefinition trainDefinition = types.get(trainId);
        if (trainDefinition != null) {
            return trainDefinition;
        }

        return types.get(defaultId);
    }

    public static TrainDefinition getDefault() {
        bootstrap();
        return types.get(defaultId);
    }

    private static List<TrainSeatDefinition> defaultSeats() {
        return List.of(
                new TrainSeatDefinition(TrainSeatType.DRIVER, TrainSeatFacing.FRONT, 0.5, 0.1, 9.0),
                new TrainSeatDefinition(TrainSeatType.PASSENGER, TrainSeatFacing.RIGHT, -0.99, 0.1, -5.9729),
                new TrainSeatDefinition(TrainSeatType.PASSENGER, TrainSeatFacing.RIGHT, -0.99, 0.1, -5.3729),
                new TrainSeatDefinition(TrainSeatType.PASSENGER, TrainSeatFacing.RIGHT, -0.99, 0.1, -4.7729),
                new TrainSeatDefinition(TrainSeatType.PASSENGER, TrainSeatFacing.RIGHT, -0.99, 0.1, -4.1729),
                new TrainSeatDefinition(TrainSeatType.PASSENGER, TrainSeatFacing.RIGHT, -0.99, 0.1, -3.5729),
                new TrainSeatDefinition(TrainSeatType.PASSENGER, TrainSeatFacing.RIGHT, -0.99, 0.1, -1.2029),
                new TrainSeatDefinition(TrainSeatType.PASSENGER, TrainSeatFacing.RIGHT, -0.99, 0.1, -0.6029),
                new TrainSeatDefinition(TrainSeatType.PASSENGER, TrainSeatFacing.RIGHT, -0.99, 0.1, -0.0029),
                new TrainSeatDefinition(TrainSeatType.PASSENGER, TrainSeatFacing.RIGHT, -0.99, 0.1, 0.5971),
                new TrainSeatDefinition(TrainSeatType.PASSENGER, TrainSeatFacing.RIGHT, -0.99, 0.1, 1.1971),
                new TrainSeatDefinition(TrainSeatType.PASSENGER, TrainSeatFacing.RIGHT, -0.99, 0.1, 3.5571),
                new TrainSeatDefinition(TrainSeatType.PASSENGER, TrainSeatFacing.RIGHT, -0.99, 0.1, 4.1571),
                new TrainSeatDefinition(TrainSeatType.PASSENGER, TrainSeatFacing.RIGHT, -0.99, 0.1, 4.7571),
                new TrainSeatDefinition(TrainSeatType.PASSENGER, TrainSeatFacing.RIGHT, -0.99, 0.1, 5.3571),
                new TrainSeatDefinition(TrainSeatType.PASSENGER, TrainSeatFacing.RIGHT, -0.99, 0.1, 5.9571),
                new TrainSeatDefinition(TrainSeatType.PASSENGER, TrainSeatFacing.RIGHT, -0.99, 0.1, -8.5271),
                new TrainSeatDefinition(TrainSeatType.PASSENGER, TrainSeatFacing.RIGHT, -0.99, 0.1, -9.1271),
                new TrainSeatDefinition(TrainSeatType.PASSENGER, TrainSeatFacing.LEFT, 0.99, 0.1, -5.9729),
                new TrainSeatDefinition(TrainSeatType.PASSENGER, TrainSeatFacing.LEFT, 0.99, 0.1, -5.3729),
                new TrainSeatDefinition(TrainSeatType.PASSENGER, TrainSeatFacing.LEFT, 0.99, 0.1, -4.7729),
                new TrainSeatDefinition(TrainSeatType.PASSENGER, TrainSeatFacing.LEFT, 0.99, 0.1, -4.1729),
                new TrainSeatDefinition(TrainSeatType.PASSENGER, TrainSeatFacing.LEFT, 0.99, 0.1, -3.5729),
                new TrainSeatDefinition(TrainSeatType.PASSENGER, TrainSeatFacing.LEFT, 0.99, 0.1, -1.2029),
                new TrainSeatDefinition(TrainSeatType.PASSENGER, TrainSeatFacing.LEFT, 0.99, 0.1, -0.6029),
                new TrainSeatDefinition(TrainSeatType.PASSENGER, TrainSeatFacing.LEFT, 0.99, 0.1, -0.0029),
                new TrainSeatDefinition(TrainSeatType.PASSENGER, TrainSeatFacing.LEFT, 0.99, 0.1, 0.5971),
                new TrainSeatDefinition(TrainSeatType.PASSENGER, TrainSeatFacing.LEFT, 0.99, 0.1, 1.1971),
                new TrainSeatDefinition(TrainSeatType.PASSENGER, TrainSeatFacing.LEFT, 0.99, 0.1, 3.5571),
                new TrainSeatDefinition(TrainSeatType.PASSENGER, TrainSeatFacing.LEFT, 0.99, 0.1, 4.1571),
                new TrainSeatDefinition(TrainSeatType.PASSENGER, TrainSeatFacing.LEFT, 0.99, 0.1, 4.7571),
                new TrainSeatDefinition(TrainSeatType.PASSENGER, TrainSeatFacing.LEFT, 0.99, 0.1, 5.3571),
                new TrainSeatDefinition(TrainSeatType.PASSENGER, TrainSeatFacing.LEFT, 0.99, 0.1, 5.9571),
                new TrainSeatDefinition(TrainSeatType.PASSENGER, TrainSeatFacing.LEFT, 0.99, 0.1, -8.5271),
                new TrainSeatDefinition(TrainSeatType.PASSENGER, TrainSeatFacing.LEFT, 0.99, 0.1, -9.1271)
        );
    }
}
