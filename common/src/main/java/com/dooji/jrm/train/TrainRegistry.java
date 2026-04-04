package com.dooji.jrm.train;

import com.dooji.jrm.Constants;
import com.dooji.jrm.train.door.TrainDoorAxis;
import com.dooji.jrm.train.door.TrainDoorConfig;
import com.dooji.jrm.train.door.TrainDoorPart;
import com.dooji.jrm.train.door.TrainDoorSide;
import com.dooji.jrm.train.safety.ats.TrainAtsPConfig;
import com.dooji.jrm.train.safety.ats.TrainAtsType;
import com.dooji.jrm.train.seat.TrainSeatDefinition;
import com.dooji.jrm.train.seat.TrainSeatFacing;
import com.dooji.jrm.train.seat.TrainSeatType;
import com.dooji.jrm.train.simulation.BrakeSystemType;
import com.dooji.jrm.train.simulation.TrainBrakeCylinderConfig;
import com.dooji.jrm.train.simulation.TrainPressureConfig;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.resources.ResourceLocation;

public class TrainRegistry {
    public static final ResourceLocation defaultId = ResourceLocation.fromNamespaceAndPath(Constants.MOD_ID, "jnr_101_car");
    private static final Map<ResourceLocation, TrainDefinition> types = new LinkedHashMap<>();

    private static final String DEFAULT_ACCEL_CURVES_DATA = """
            1.2,1.2,15,15,4
            2,2,23,23,3.2
            2,2,43,43,3.4
            2,2,63,63,3.5
            """;

    private static final String DEFAULT_MOTOR_P1_DATA = """
            1,30,4
            1,52,6
            1,52,2
            1,52,2
            1,52,3
            1,52,3
            1,52,4
            1,52,4
            1,52,4
            1,52,5
            1,52,5
            1,52,6
            1,52,6
            1,52,6
            1,52,7
            1,52,8
            1,53,10
            1,54,11
            1,56,12
            1,57,13
            1,58,15
            1,59,16
            1,61,17
            1,62,18
            1,63,20
            1,64,21
            1,66,23
            1,67,25
            1,68,26
            1,69,28
            1,71,30
            1,72,31
            1,73,33
            1,74,34
            1,75,36
            1,77,38
            1,78,39
            1,79,41
            1,80,44
            1,82,45
            1,83,45
            1,84,46
            1,85,47
            1,87,47
            1,88,48
            1,89,49
            1,90,49
            1,91,50
            1,93,50
            1,94,51
            1,95,52
            1,96,52
            1,98,53
            1,99,54
            1,100,54
            1,101,55
            1,103,56
            1,104,56
            1,105,57
            1,106,57
            1,108,57
            1,109,57
            1,110,57
            1,111,57
            1,112,57
            1,114,57
            1,115,57
            1,116,57
            1,117,57
            1,119,57
            1,120,57
            1,121,57
            1,122,57
            1,124,57
            1,125,57
            1,126,57
            1,127,57
            1,128,57
            1,130,56
            1,131,56
            1,132,56
            1,133,56
            1,135,56
            1,136,56
            1,137,56
            1,138,56
            1,140,56
            1,141,56
            1,142,55
            1,143,54
            1,145,53
            1,146,52
            1,147,51
            1,148,50
            1,149,50
            1,151,49
            1,152,48
            1,153,47
            1,154,46
            1,156,45
            1,157,44
            1,158,43
            1,159,42
            1,161,41
            1,162,40
            1,163,39
            1,164,39
            1,165,38
            1,167,37
            1,168,36
            1,169,35
            1,170,34
            1,172,33
            1,173,32
            1,174,31
            1,175,30
            1,177,29
            1,178,28
            1,179,28
            1,180,27
            1,182,26
            1,183,25
            1,184,24
            1,185,23
            1,186,22
            1,188,21
            1,189,20
            1,190,19
            1,191,18
            1,193,17
            1,194,17
            1,195,16
            1,196,15
            1,198,14
            1,199,13
            1,200,12
            1,201,11
            1,202,10
            1,204,9
            1,205,8
            1,206,7
            1,207,6
            1,209,6
            1,210,5
            1,211,4
            1,212,3
            -1,214,2
            -1,215,1
            -1,216,0
            -1,71,0
            -1,76,0
            -1,76,0
            -1,76,0
            -1,77,0
            -1,77,0
            -1,77,0
            -1,78,0
            -1,78,0
            -1,78,1
            -1,78,1
            -1,78,1
            -1,79,1
            -1,79,1
            -1,79,1
            -1,80,1
            -1,80,1
            -1,80,1
            -1,80,1
            -1,80,4
            -1,81,5
            -1,81,6
            -1,81,6
            -1,82,7
            -1,82,8
            -1,82,9
            -1,82,10
            -1,82,11
            3,83,12
            3,83,13
            3,83,14
            3,84,15
            3,84,16
            3,84,17
            3,84,17
            3,84,18
            3,85,19
            3,85,20
            3,85,21
            3,86,22
            3,86,23
            3,86,24
            3,86,25
            3,86,26
            3,87,27
            3,87,27
            3,87,28
            3,88,29
            3,88,30
            3,88,31
            3,88,32
            3,88,33
            3,89,34
            3,89,35
            3,89,36
            3,90,37
            3,90,38
            3,90,38
            3,90,39
            3,90,40
            3,91,41
            3,91,41
            3,91,41
            3,92,42
            3,92,42
            3,92,42
            3,92,42
            3,92,42
            3,93,43
            3,93,43
            3,93,43
            3,94,43
            3,94,43
            3,94,43
            3,94,43
            3,94,43
            3,95,43
            3,95,43
            3,95,43
            3,96,43
            3,96,43
            3,96,43
            3,96,43
            3,96,43
            3,97,43
            3,97,43
            3,97,42
            3,98,42
            3,98,42
            3,98,42
            3,98,42
            3,98,42
            3,99,42
            3,99,42
            3,99,42
            3,100,42
            3,100,42
            3,100,42
            3,100,42
            3,100,42
            3,101,42
            3,101,42
            3,101,42
            3,102,42
            3,102,42
            3,102,42
            3,102,41
            3,102,41
            3,103,41
            3,103,41
            3,103,41
            3,104,41
            3,104,40
            3,104,40
            3,104,40
            3,104,40
            3,105,40
            3,105,40
            3,105,39
            3,106,39
            3,106,39
            3,106,39
            3,106,39
            3,106,39
            3,107,38
            3,107,38
            3,107,38
            3,108,38
            3,108,38
            3,108,38
            3,108,37
            3,108,37
            3,109,37
            3,109,37
            3,109,37
            3,110,37
            3,110,36
            3,110,36
            3,110,36
            3,110,36
            3,111,36
            3,111,36
            3,111,35
            3,112,35
            3,112,35
            3,112,35
            3,112,35
            3,112,35
            3,113,34
            3,113,34
            3,113,34
            3,114,34
            3,114,34
            3,114,34
            3,114,33
            3,114,33
            3,115,33
            3,115,33
            3,115,33
            3,116,33
            3,116,32
            3,116,32
            3,116,32
            3,116,32
            3,117,32
            3,117,32
            3,117,31
            3,118,31
            3,118,31
            3,118,31
            3,118,31
            3,118,31
            3,119,30
            3,119,30
            3,119,30
            3,120,30
            3,120,30
            3,120,30
            3,120,29
            3,120,29
            3,121,29
            3,121,29
            3,121,29
            3,122,29
            3,122,28
            3,122,28
            3,122,28
            3,122,28
            3,123,28
            3,123,28
            3,123,27
            3,124,27
            3,124,27
            3,124,27
            3,124,27
            3,124,27
            3,125,27
            3,125,26
            3,125,26
            3,126,26
            3,126,26
            3,126,26
            3,126,26
            3,126,25
            3,127,25
            3,127,25
            3,127,25
            3,128,25
            3,128,25
            3,128,24
            3,128,24
            3,128,24
            3,129,24
            3,129,24
            3,129,24
            3,130,23
            3,130,23
            3,130,23
            3,130,23
            3,130,23
            3,131,23
            3,131,22
            3,131,22
            3,132,22
            3,132,22
            3,132,22
            3,132,22
            3,132,21
            3,133,21
            3,133,21
            3,133,21
            3,134,21
            3,134,21
            3,134,20
            3,134,20
            3,134,20
            3,135,20
            3,135,20
            3,135,20
            3,136,19
            3,136,19
            3,136,19
            3,136,19
            3,136,19
            3,137,19
            3,137,18
            3,137,18
            3,138,18
            3,138,18
            3,138,18
            3,138,18
            3,138,17
            3,139,17
            3,139,17
            3,139,17
            3,140,17
            3,140,17
            3,140,16
            3,140,16
            3,140,16
            3,141,16
            3,141,16
            3,141,16
            3,142,15
            3,142,15
            3,142,15
            3,142,15
            3,142,15
            3,143,15
            3,143,14
            3,143,14
            3,144,14
            3,144,14
            3,144,14
            3,144,14
            3,144,13
            3,145,13
            3,145,13
            3,145,13
            3,146,12
            3,146,12
            3,146,11
            3,146,11
            3,146,11
            3,147,10
            3,147,10
            3,147,10
            3,148,9
            3,148,9
            3,148,9
            3,148,9
            3,148,8
            3,149,8
            3,149,8
            3,149,7
            3,150,7
            3,150,7
            3,150,6
            3,150,6
            3,150,6
            3,151,5
            3,151,5
            3,151,5
            3,152,4
            3,152,4
            3,152,4
            3,152,4
            3,152,3
            3,153,3
            3,153,3
            3,153,2
            3,154,2
            -1,154,2
            """;

    private static final String DEFAULT_MOTOR_P2_DATA = """
            -1,100,85
            0,100,85
            0,100,85
            0,100,85
            0,100,85
            0,100,85
            0,100,85
            0,100,85
            0,100,85
            0,100,85
            0,100,85
            0,100,85
            0,100,85
            0,100,85
            0,100,85
            0,100,85
            0,100,85
            0,100,85
            0,100,85
            0,100,85
            0,100,85
            0,100,85
            0,100,85
            0,100,85
            0,100,85
            -1,100,85
            -1,100,85
            -1,100,85
            -1,100,85
            -1,100,85
            -1,100,85
            -1,100,85
            -1,100,85
            -1,100,85
            -1,100,85
            -1,100,85
            -1,100,85
            -1,100,85
            -1,100,85
            -1,100,85
            -1,100,85
            -1,100,85
            -1,100,85
            -1,100,85
            -1,100,85
            -1,100,85
            -1,100,85
            -1,100,85
            -1,10,85
            -1,10,85
            -1,10,54
            -1,69,4
            -1,54,4
            -1,55,4
            -1,55,4
            -1,56,1
            -1,56,1
            -1,57,3
            2,58,4
            2,58,6
            2,59,7
            2,59,9
            2,60,10
            2,61,12
            2,61,13
            2,62,15
            2,62,16
            2,63,18
            2,64,19
            2,64,21
            2,65,22
            2,66,24
            2,66,25
            2,67,27
            2,67,28
            2,68,30
            2,69,31
            2,69,33
            2,70,34
            2,70,36
            2,71,38
            2,72,39
            2,72,41
            2,73,42
            2,73,44
            2,74,45
            2,75,47
            2,75,48
            2,76,50
            2,76,51
            2,77,53
            2,78,54
            2,78,56
            2,79,57
            2,79,59
            2,80,60
            2,81,62
            2,81,63
            2,82,65
            2,82,66
            2,83,68
            2,84,69
            2,84,71
            2,85,71
            2,86,71
            2,86,71
            2,87,71
            2,87,71
            2,88,71
            2,89,71
            2,89,71
            2,90,71
            2,90,71
            2,91,71
            2,92,71
            2,92,71
            2,93,71
            2,93,71
            2,94,71
            2,95,71
            2,95,71
            2,96,71
            2,96,71
            2,97,71
            2,98,71
            2,98,71
            2,99,71
            2,99,71
            2,100,71
            2,101,71
            2,101,71
            2,102,71
            2,102,71
            2,103,71
            2,104,71
            2,104,71
            2,105,71
            2,106,71
            2,106,71
            2,107,71
            2,107,71
            2,108,71
            2,109,71
            2,109,71
            2,110,71
            2,110,71
            2,111,71
            2,112,71
            2,112,71
            2,113,71
            2,113,71
            2,114,71
            2,115,71
            2,115,71
            2,116,71
            2,116,71
            2,117,71
            2,118,71
            2,118,71
            2,119,71
            2,119,71
            2,120,71
            2,121,71
            2,121,71
            2,122,71
            2,123,71
            2,123,71
            2,124,71
            2,124,71
            2,125,71
            2,126,71
            2,126,71
            2,127,71
            2,127,71
            2,128,71
            2,129,71
            2,129,71
            2,130,71
            2,130,71
            2,131,71
            2,132,71
            2,132,71
            2,133,71
            2,133,71
            2,134,71
            2,135,71
            2,135,71
            2,136,71
            2,136,71
            2,137,71
            2,138,71
            2,138,71
            2,139,71
            2,139,69
            2,140,68
            2,141,66
            2,141,65
            2,142,63
            2,143,61
            2,143,60
            2,144,58
            2,144,57
            2,145,55
            2,146,53
            2,146,52
            2,147,50
            2,147,49
            2,148,47
            2,149,45
            2,149,44
            2,150,42
            2,150,41
            2,151,39
            2,152,37
            2,152,36
            2,153,34
            2,153,32
            2,154,31
            2,155,29
            2,155,28
            2,156,26
            2,156,24
            2,157,23
            2,158,21
            2,158,20
            2,159,18
            2,159,16
            2,160,15
            2,161,13
            2,161,12
            -1,162,10
            """;

    private static final String DEFAULT_MOTOR_B2_DATA = """
            -1,102,83
            -1,102,83
            -1,102,83
            -1,102,83
            -1,102,83
            -1,102,83
            -1,102,83
            -1,102,83
            -1,102,83
            -1,102,83
            -1,102,83
            -1,102,83
            -1,102,83
            -1,102,83
            -1,102,83
            -1,102,83
            -1,102,83
            -1,102,83
            -1,102,83
            -1,102,83
            -1,102,83
            -1,102,83
            -1,102,83
            -1,102,83
            -1,102,83
            -1,102,83
            -1,102,83
            -1,102,83
            -1,102,83
            -1,102,83
            -1,102,83
            -1,102,83
            -1,102,83
            -1,102,83
            -1,102,83
            -1,102,83
            -1,102,83
            -1,102,83
            -1,102,83
            -1,102,83
            -1,102,83
            -1,102,83
            -1,102,83
            -1,102,83
            -1,102,83
            -1,102,38
            -1,28,33
            -1,28,28
            -1,28,24
            -1,28,19
            -1,10,54
            -1,69,4
            -1,54,4
            -1,55,4
            -1,55,4
            -1,56,1
            -1,56,1
            -1,57,3
            2,58,4
            2,58,6
            2,59,7
            2,59,9
            2,60,10
            2,61,12
            2,61,13
            2,62,15
            2,62,16
            2,63,18
            2,64,19
            2,64,21
            2,65,22
            2,66,24
            2,66,25
            2,67,27
            2,67,28
            2,68,30
            2,69,31
            2,69,33
            2,70,34
            2,70,36
            2,71,38
            2,72,39
            2,72,41
            2,73,42
            2,73,44
            2,74,45
            2,75,47
            2,75,48
            2,76,50
            2,76,51
            2,77,53
            2,78,54
            2,78,56
            2,79,57
            2,79,59
            2,80,60
            2,81,62
            2,81,63
            2,82,65
            2,82,66
            2,83,68
            2,84,69
            2,84,71
            2,85,71
            2,86,71
            2,86,71
            2,87,71
            2,87,71
            2,88,71
            2,89,71
            2,89,71
            2,90,71
            2,90,71
            2,91,71
            2,92,71
            2,92,71
            2,93,71
            2,93,71
            2,94,71
            2,95,71
            2,95,71
            2,96,71
            2,96,71
            2,97,71
            2,98,71
            2,98,71
            2,99,71
            2,99,71
            2,100,71
            2,101,71
            2,101,71
            2,102,71
            2,102,71
            2,103,71
            2,104,71
            2,104,71
            2,105,71
            2,106,71
            2,106,71
            2,107,71
            2,107,71
            2,108,71
            2,109,71
            2,109,71
            2,110,71
            2,110,71
            2,111,71
            2,112,71
            2,112,71
            2,113,71
            2,113,71
            2,114,71
            2,115,71
            2,115,71
            2,116,71
            2,116,71
            2,117,71
            2,118,71
            2,118,71
            2,119,71
            2,119,71
            2,120,71
            2,121,71
            2,121,71
            2,122,71
            2,123,71
            2,123,71
            2,124,71
            2,124,71
            2,125,71
            2,126,71
            2,126,71
            2,127,71
            2,127,71
            2,128,71
            2,129,71
            2,129,71
            2,130,71
            2,130,71
            2,131,71
            2,132,71
            2,132,71
            2,133,71
            2,133,71
            2,134,71
            2,135,71
            2,135,71
            2,136,71
            2,136,71
            2,137,71
            2,138,71
            2,138,71
            2,139,71
            2,139,69
            2,140,68
            2,141,66
            2,141,65
            2,142,63
            2,143,61
            2,143,60
            2,144,58
            2,144,57
            2,145,55
            2,146,53
            2,146,52
            2,147,50
            2,147,49
            2,148,47
            2,149,45
            2,149,44
            2,150,42
            2,150,41
            2,151,39
            2,152,37
            2,152,36
            2,153,34
            2,153,32
            2,154,31
            2,155,29
            2,155,28
            2,156,26
            2,156,24
            2,157,23
            2,158,21
            2,158,20
            2,159,18
            2,159,16
            2,160,15
            2,161,13
            2,161,12
            -1,162,10
            """;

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

        register(defaultId, createDefaultTrainDefinition());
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

    private static TrainDefinition createDefaultTrainDefinition() {
        List<TrainMotorEntry> motorP1 = parseMotorEntries(DEFAULT_MOTOR_P1_DATA);
        List<TrainMotorEntry> motorP2 = parseMotorEntries(DEFAULT_MOTOR_P2_DATA);
        List<TrainMotorEntry> motorB1 = List.copyOf(motorP1.subList(1, motorP1.size()));
        List<TrainMotorEntry> motorB2 = parseMotorEntries(DEFAULT_MOTOR_B2_DATA);

        double serviceBrakeDecelKmhPerSec = 3.0;
        double emergencyBrakeDecelKmhPerSec = 3.5;
        double carMassKg = 30600.0;
        double brakeForcePerKpaN = 0.0;
        double maxBrakeForcePerCarN = 0.0;

        return new TrainDefinition(
                defaultId, 14.14726, 2.9, 2.9,
                19.94726f, 2.825f, 3.190002f, 3.64f,
                1.80214f, 1.07432f, 1.07432f, 0.0625f,
                100.0, 2.0, 30.6, serviceBrakeDecelKmhPerSec,
                emergencyBrakeDecelKmhPerSec, 4, 8, 0.0025,
                1.2, new TrainPressureConfig(500.0, 500.0, 730.0, 830.0, 672.5), new TrainMoveConfig(150.0, 150.0),
                new TrainBrakeCylinderConfig(0.02, 1.2, 1.0, 3.0, 5.0, 5.0, 70.0, 50.0, 500.0),
                new TrainMotorTable(motorP1, motorP2, motorB1, motorB2), parseAccelCurves(DEFAULT_ACCEL_CURVES_DATA),
                null, defaultDoors(),
                defaultSeats(), List.of(), List.of(), 19.5,
                carMassKg, 10.02, -10.02, brakeForcePerKpaN,
                1.0, maxBrakeForcePerCarN, BrakeSystemType.EP_STRAIGHT_AIR, 0.032,
                0.3, 7.0e-5, 1.0e-4, 2.0e-4,
                0.72, 120.0, 300.0, 4.0,
                TrainAtsType.ATS_P, new TrainAtsPConfig(3.0, 3.5, 30.0, 2.0, 0.8, 45.0, 0.2, 0.5, 1.0, 0.2, 8.0, 2.0, 0.5, 0.5, 1.0),
                new TrainElectricConfig(1500.0, 100.0, 300.0, 1860.0, 5.6, 0.43, 4, 300.0, 0.0, 0.0, 0.0, 0.9, List.of(80.0, 158.0, 231.0, 300.0, 300.0), 200.0, 400.0),
                false, false, 0.0, false,
                TrainSuspensionConfig.defaults(), 3.190002 * 0.45, 0.0
        );
    }

    private static List<TrainAccelCurve> parseAccelCurves(String data) {
        List<TrainAccelCurve> curves = new ArrayList<>();
        for (String line : data.split("\\R")) {
            String trimmed = line.trim();
            if (trimmed.isEmpty()) {
                continue;
            }

            String[] parts = trimmed.split(",");
            if (parts.length < 5) {
                continue;
            }

            curves.add(new TrainAccelCurve(
                    Double.parseDouble(parts[0].trim()),
                    Double.parseDouble(parts[1].trim()),
                    Double.parseDouble(parts[2].trim()),
                    Double.parseDouble(parts[3].trim()),
                    Double.parseDouble(parts[4].trim())
            ));
        }

        return List.copyOf(curves);
    }

    private static List<TrainMotorEntry> parseMotorEntries(String data) {
        List<TrainMotorEntry> entries = new ArrayList<>();
        for (String line : data.split("\\R")) {
            String trimmed = line.trim();
            if (trimmed.isEmpty()) {
                continue;
            }

            String[] parts = trimmed.split(",");
            if (parts.length < 3) {
                continue;
            }

            entries.add(new TrainMotorEntry(
                    Integer.parseInt(parts[0].trim()),
                    Float.parseFloat(parts[1].trim()),
                    Float.parseFloat(parts[2].trim())
            ));
        }

        return List.copyOf(entries);
    }

    private static TrainDoorConfig defaultDoors() {
        return new TrainDoorConfig(
                0.65, 1.0, 0.0, 2.0, 2.0,
                List.of(
                        new TrainDoorPart(TrainDoorSide.LEFT, TrainDoorAxis.Z, 0.65, 2, 1.0, numberedParts("door_L_", 8)),
                        new TrainDoorPart(TrainDoorSide.RIGHT, TrainDoorAxis.Z, 0.65, 2, -1.0, numberedParts("door_R_", 8))
                )
        );
    }

    private static List<String> numberedParts(String prefix, int count) {
        List<String> parts = new ArrayList<>(count);
        for (int i = 1; i <= count; i++) {
            parts.add(prefix + i);
        }

        return List.copyOf(parts);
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
