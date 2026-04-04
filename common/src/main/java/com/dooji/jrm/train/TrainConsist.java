package com.dooji.jrm.train;

import com.dooji.jrm.entity.TrainEntity;
import com.dooji.jrm.train.simulation.BrakeCylinderState;
import com.dooji.jrm.train.simulation.BrakePipeModel;
import com.dooji.jrm.train.simulation.OrificeFlow;
import com.dooji.jrm.train.simulation.PneumaticReservoir;
import com.dooji.jrm.train.simulation.TrainBrakeCylinderConfig;
import com.dooji.jrm.train.simulation.TrainPressureConfig;
import com.dooji.jrm.train.simulation.TrainPhysics;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.UUID;

public class TrainConsist {
    private static final double compressorRateKpaPerSec = 5.0;
    private static final double stopHoldSpeedMs = 0.15;

    public static final class CarState {
        private final TrainEntity train;
        private final TrainDefinition trainDefinition;
        private final double lengthMeters;
        private final double massKg;
        private final double brakeForcePerKpaN;
        private final double brakeEfficiency;
        private final double maxBrakeForceN;
        private final TrainBrakeCylinderConfig brakeCylinderConfig;
        private final TrainPressureConfig pressureConfig;
        private final double bcVolumeM3;
        private final double applyPortAreaM2;
        private final double releasePortAreaM2;
        private final double emergencyPortAreaM2;
        private final double dischargeCoeff;
        private final double emergencyBpDropRateKpaPerS;
        private final double emergencyBpAbsoluteKpa;
        private final double lapDeadbandKpa;
        private double brakeCylinderKpa;
        private double brakePipeKpa;
        private double brakePipeRefKpa;
        private double brakePipeDropRateKpaPerSec;
        private double mainReservoirKpa;
        private double lastBrakePipeKpa = Double.NaN;
        private double sampleDistanceMeters;
        private double lineCurrentA;
        private double tractionCurrentA;
        private boolean linePowered;
        private BrakeCylinderState.Mode brakeCylinderMode = BrakeCylinderState.Mode.RELEASE;
        private boolean compressorActive;
        private PneumaticReservoir brakeCylinder;
        private boolean inverted;

        public CarState(TrainEntity train, TrainDefinition trainDefinition, boolean inverted) {
            this.train = train;
            this.trainDefinition = trainDefinition;
            this.lengthMeters = trainDefinition.carLengthMeters();
            this.massKg = trainDefinition.carMassKg();
            this.brakeForcePerKpaN = trainDefinition.brakeForcePerKpaN();
            this.brakeEfficiency = trainDefinition.brakeEfficiency();
            this.maxBrakeForceN = trainDefinition.maxBrakeForcePerCarN();
            this.brakeCylinderConfig = trainDefinition.brakeCylinder();
            this.pressureConfig = trainDefinition.pressure();
            this.bcVolumeM3 = trainDefinition.bcVolumeM3();
            this.applyPortAreaM2 = trainDefinition.applyPortAreaM2();
            this.releasePortAreaM2 = trainDefinition.releasePortAreaM2();
            this.emergencyPortAreaM2 = trainDefinition.emergencyPortAreaM2();
            this.dischargeCoeff = trainDefinition.dischargeCoeff();
            this.emergencyBpDropRateKpaPerS = trainDefinition.emergencyBpDropRateKpaPerS();
            this.emergencyBpAbsoluteKpa = trainDefinition.emergencyBpAbsoluteKpa();
            this.lapDeadbandKpa = trainDefinition.lapDeadbandKpa();
            this.brakeCylinderKpa = Math.max(0.0, train.getBrakeCylinderKpa());
            this.brakeCylinder = new PneumaticReservoir(this.bcVolumeM3, this.brakeCylinderKpa);
            this.compressorActive = train.isCompressorActive();
            this.inverted = inverted;
        }

        public TrainEntity train() {
            return train;
        }

        public TrainDefinition trainDefinition() {
            return trainDefinition;
        }

        public double massKg() {
            return massKg;
        }

        public double weightTons() {
            return massKg / 1000.0;
        }

        public double brakeCylinderKpa() {
            return brakeCylinderKpa;
        }

        public double brakePipeKpa() {
            return brakePipeKpa;
        }

        public double brakePipeRefKpa() {
            return brakePipeRefKpa;
        }

        public double brakePipeDropRateKpaPerSec() {
            return brakePipeDropRateKpaPerSec;
        }

        public double mainReservoirKpa() {
            return mainReservoirKpa;
        }

        public BrakeCylinderState.Mode brakeCylinderMode() {
            return brakeCylinderMode;
        }

        public boolean compressorActive() {
            return compressorActive;
        }

        public double tractionCurrentA() {
            return tractionCurrentA;
        }

        public boolean linePowered() {
            return linePowered;
        }

        public boolean inverted() {
            return inverted;
        }

        public TrainCouplerEnd consistFrontEnd() {
            return inverted ? TrainCouplerEnd.REAR : TrainCouplerEnd.FRONT;
        }

        public TrainCouplerEnd consistRearEnd() {
            return inverted ? TrainCouplerEnd.FRONT : TrainCouplerEnd.REAR;
        }

        void setTractionCurrentA(double currentA) {
            tractionCurrentA = Math.max(0.0, currentA);
        }

        void setLinePowered(boolean powered) {
            linePowered = powered;
        }
    }

    private final List<CarState> cars;
    private final UUID consistId;
    private BrakePipeModel brakePipe;
    private double brakePipeNormalKpa;
    private double totalLengthMeters;
    private double pipeLengthMeters;
    private double totalMassKg;
    private double totalBrakeForceN;
    private double totalLineCurrentA;
    private double lastTractiveForceN;
    private PneumaticReservoir mainReservoir;
    private boolean compressorActive;
    private TrainEntity controlLead;

    private TrainConsist(UUID consistId) {
        this.consistId = consistId != null ? consistId : UUID.randomUUID();
        this.cars = new ArrayList<>();
    }

    public TrainConsist(List<TrainEntity> orderedCars) {
        this(orderedCars.isEmpty() ? null : orderedCars.get(0).getConsistId(), orderedCars);
    }

    public TrainConsist(UUID consistId, List<TrainEntity> orderedCars) {
        this(consistId);
        for (TrainEntity train : orderedCars) {
            TrainDefinition trainDefinition = train.getDefinition();
            cars.add(new CarState(train, trainDefinition, false));
        }

        controlLead = cars.isEmpty() ? null : cars.get(0).train;

        rebuildGeometry();
        initReservoirs();
    }

    public static TrainConsist createConsist(UUID consistId, List<Entry> orderedEntries) {
        TrainConsist consist = new TrainConsist(consistId);
        for (Entry entry : orderedEntries) {
            TrainEntity train = entry.train();
            TrainDefinition trainDefinition = train.getDefinition();
            consist.cars.add(new CarState(train, trainDefinition, entry.inverted()));
        }

        consist.controlLead = consist.cars.isEmpty() ? null : consist.cars.get(0).train;
        consist.rebuildGeometry();
        consist.initReservoirs();
        return consist;
    }

    public UUID consistId() {
        return consistId;
    }

    public List<CarState> cars() {
        return List.copyOf(cars);
    }

    public List<Entry> entries() {
        List<Entry> entries = new ArrayList<>(cars.size());
        for (CarState car : cars) {
            entries.add(new Entry(car.train, car.inverted()));
        }

        return List.copyOf(entries);
    }

    List<CarState> mutableCars() {
        return cars;
    }

    public double totalMassKg() {
        return totalMassKg;
    }

    public double totalLengthMeters() {
        return totalLengthMeters;
    }

    public double totalBrakeForceN() {
        return totalBrakeForceN;
    }

    public double totalLineCurrentA() {
        return totalLineCurrentA;
    }

    public double lastTractiveForceN() {
        return lastTractiveForceN;
    }

    public double headPipeKpa() {
        return brakePipe != null ? brakePipe.headKpa() : brakePipeNormalKpa;
    }

    public double tailPipeKpa() {
        if (brakePipe == null || cars.isEmpty()) {
            return brakePipeNormalKpa;
        }

        return brakePipe.localKpa(totalLengthMeters);
    }

    public double headBrakeCylinderKpa() {
        return cars.isEmpty() ? 0.0 : cars.get(0).brakeCylinderKpa;
    }

    public double tailBrakeCylinderKpa() {
        return cars.isEmpty() ? 0.0 : cars.get(cars.size() - 1).brakeCylinderKpa;
    }

    public double mainReservoirKpa() {
        return mainReservoir != null ? mainReservoir.gaugeKpa() : 0.0;
    }

    public boolean isCompressorActive() {
        return compressorActive;
    }

    public boolean isLead(TrainEntity train) {
        return train != null && train == controlLead;
    }

    public boolean isTail(TrainEntity train) {
        return !cars.isEmpty() && cars.get(cars.size() - 1).train == train;
    }

    public TrainEntity lead() {
        return controlLead;
    }

    public boolean isCouplerAvailable(TrainEntity train, TrainCouplerEnd end) {
        if (train == null || end == null || cars.isEmpty()) {
            return false;
        }

        if (cars.get(0).train == train && cars.get(0).consistFrontEnd() == end) {
            return true;
        }

        return cars.get(cars.size() - 1).train == train && cars.get(cars.size() - 1).consistRearEnd() == end;
    }

    public int indexOf(TrainEntity train) {
        if (train == null) {
            return -1;
        }

        for (int i = 0; i < cars.size(); i++) {
            if (cars.get(i).train == train) {
                return i;
            }
        }

        return -1;
    }

    public boolean setLead(TrainEntity train) {
        if (train == null || cars.isEmpty()) {
            return false;
        }

        int index = -1;
        for (int i = 0; i < cars.size(); i++) {
            if (cars.get(i).train == train) {
                index = i;
                break;
            }
        }

        if (index < 0) {
            return false;
        }

        if (index == 0) {
            controlLead = train;
            return true;
        }
        if (index != cars.size() - 1) {
            return false;
        }

        reverseOrder();
        controlLead = train;
        return true;
    }

    void restoreLead(TrainEntity train) {
        if (train == null) {
            return;
        }

        int index = indexOf(train);
        if (index < 0) {
            return;
        }

        if (index == cars.size() - 1) {
            reverseOrder();
        }

        controlLead = train;
    }

    public void updatePhysics(TrainEntity lead, int notch, double deltaTimeSeconds) {
        if (cars.isEmpty()) {
            return;
        }

        ensureBrakePipe(lead.getDefinition());
        TrainPowerSystem.updateConsist(this, lead, notch, deltaTimeSeconds);
        updateBrakePressures(lead, notch, deltaTimeSeconds);

        double speedMs = lead.getSpeed() * 20.0;
        double tractiveForce = computeTractiveForce(lead, notch, speedMs);
        lastTractiveForceN = tractiveForce;
        double brakeForceMag = computeTotalBrakeForce(notch);
        double brakeForce;
        if (Math.abs(speedMs) > 1.0e-4) {
            brakeForce = Math.copySign(brakeForceMag, speedMs);
        } else {
            brakeForce = 0.0;
        }

        double rollingResistanceForce = computeTotalRollingResistance(speedMs);
        double aerodynamicDragForce = computeTotalAerodynamicDrag(speedMs);
        double gradeForce = TrainPhysics.computeGradeForce(totalMassKg, lead.getRailDirection());
        double netForce = tractiveForce - brakeForce - gradeForce - rollingResistanceForce - aerodynamicDragForce;
        double nextSpeedMs;

        if (shouldHoldAtZero(speedMs, tractiveForce, gradeForce, brakeForceMag)) {
            nextSpeedMs = 0.0;
        } else {
            double accelMs2 = totalMassKg <= 0.0 ? 0.0 : netForce / totalMassKg;
            nextSpeedMs = speedMs + accelMs2 * deltaTimeSeconds;
            if (speedMs * nextSpeedMs < 0.0 && shouldHoldAtZero(0.0, tractiveForce, gradeForce, brakeForceMag)) {
                nextSpeedMs = 0.0;
            }
        }

        double maxSpeedMs = lead.getDefinition().maxSpeedKmh() / 3.6;
        nextSpeedMs = Mth.clamp(nextSpeedMs, -maxSpeedMs, maxSpeedMs);
        lead.setSpeed(nextSpeedMs / 20.0);
        applyStatesToEntities();
    }

    public void applyStatesToEntities() {
        TrainEntity lead = lead();
        double speed = lead != null ? lead.getSpeed() : 0.0;
        boolean doorLeft = lead != null && lead.isDoorLeftTargetOpen();
        boolean doorRight = lead != null && lead.isDoorRightTargetOpen();
        boolean lights = lead != null && lead.areInteriorLightsOn() && lead.isLinePowered();
        Vec3 leadDir = lead != null ? lead.getRailDirection() : new Vec3(0.0, 0.0, 1.0);
        for (CarState car : cars) {
            car.train.setSpeed(speed);
            car.train.applyConsistBrakeState(car);
            double lineCurrent = car.lineCurrentA;
            if (lead != null && car.train == lead) {
                lineCurrent = totalLineCurrentA;
            }

            car.train.setTractionCurrentA(car.tractionCurrentA);
            car.train.setLineCurrentA(lineCurrent);
            car.train.setLinePowered(car.linePowered);
            if (lead != null) {
                boolean invertDoors = leadDir.dot(car.train.getRailDirection()) < 0.0;
                car.train.setDoorLeftTarget(invertDoors ? doorRight : doorLeft);
                car.train.setDoorRightTarget(invertDoors ? doorLeft : doorRight);
                car.train.setInteriorLightsOn(lights && car.linePowered);
            }
        }
    }

    private void rebuildGeometry() {
        totalLengthMeters = 0.0;
        totalMassKg = 0.0;
        for (CarState car : cars) {
            totalLengthMeters += car.lengthMeters;
            totalMassKg += car.massKg;
        }

        double offset = 0.0;
        for (CarState car : cars) {
            double half = car.lengthMeters * 0.5;
            car.sampleDistanceMeters = offset + half;
            offset += car.lengthMeters;
        }
    }

    private void reverseOrder() {
        Collections.reverse(cars);
        for (CarState car : cars) {
            car.inverted = !car.inverted;
        }

        rebuildGeometry();
    }

    private void initReservoirs() {
        TrainEntity lead = lead();
        TrainDefinition trainDefinition = lead != null ? lead.getDefinition() : cars.get(0).trainDefinition;
        double initialMainReservoirKpa = lead != null ? lead.getMainReservoirKpa() : trainDefinition.pressure().mainReservoirMaxKpa();
        if (initialMainReservoirKpa <= 0.0) {
            initialMainReservoirKpa = trainDefinition.pressure().mainReservoirMaxKpa();
        }

        mainReservoir = new PneumaticReservoir(trainDefinition.mrVolumeM3(), Math.max(0.0, initialMainReservoirKpa));
        compressorActive = lead != null && lead.isCompressorActive();
    }

    private void ensureBrakePipe(TrainDefinition trainDefinition) {
        double brakePipeNormalKpa = Math.max(1.0, trainDefinition.pressure().brakePipeNormalKpa());
        if (brakePipe == null || Math.abs(brakePipeNormalKpa - this.brakePipeNormalKpa) > 1.0e-3 || Math.abs(totalLengthMeters - pipeLengthMeters) > 1.0e-3) {
            this.brakePipeNormalKpa = brakePipeNormalKpa;
            pipeLengthMeters = totalLengthMeters;
            int nodes = Math.max(5, (int) Math.ceil(totalLengthMeters / 2.0));
            double seedBrakePipeKpa = brakePipe != null ? brakePipe.headKpa() : brakePipeNormalKpa;
            brakePipe = new BrakePipeModel(totalLengthMeters, 0.032, nodes, seedBrakePipeKpa);
        }
    }

    private void updateBrakePressures(TrainEntity lead, int notch, double deltaTimeSeconds) {
        TrainDefinition trainDefinition = lead.getDefinition();
        TrainPressureConfig pressureConfig = trainDefinition.pressure();
        double brakePipeNormalKpa = Math.max(1.0, trainDefinition.pressure().brakePipeNormalKpa());
        boolean emergencyHandle = notch <= lead.getEmergencyBrakeNotch();
        double targetBrakePipeKpa = emergencyHandle ? 0.0 : brakePipeNormalKpa;
        brakePipe.step(deltaTimeSeconds, targetBrakePipeKpa);
        totalBrakeForceN = 0.0;

        for (CarState car : cars) {
            double localBrakePipeKpa = brakePipe.localKpa(car.sampleDistanceMeters);
            if (!Double.isFinite(localBrakePipeKpa) || !Double.isFinite(brakePipeNormalKpa)) {
                brakePipe.reset(brakePipeNormalKpa);
                localBrakePipeKpa = brakePipeNormalKpa;
                car.lastBrakePipeKpa = brakePipeNormalKpa;
            }

            car.brakePipeRefKpa = brakePipeNormalKpa;
            car.brakePipeKpa = localBrakePipeKpa;
            if (Double.isNaN(car.lastBrakePipeKpa)) {
                car.lastBrakePipeKpa = localBrakePipeKpa;
            }

            car.brakePipeDropRateKpaPerSec = (car.lastBrakePipeKpa - localBrakePipeKpa) / deltaTimeSeconds;
            car.lastBrakePipeKpa = localBrakePipeKpa;
            TrainPressureConfig pressure = car.pressureConfig;
            double maxAllowed = Math.max(pressure.brakeCylinderServiceMaxKpa(), pressure.brakeCylinderEmergencyMaxKpa());
            if (car.brakeCylinderConfig != null) {
                maxAllowed = Math.min(maxAllowed, car.brakeCylinderConfig.bcMaxKPa());
            }

            double serviceMax = Math.min(pressure.brakeCylinderServiceMaxKpa(), maxAllowed);
            double emergencyMax = Math.min(pressure.brakeCylinderEmergencyMaxKpa(), maxAllowed);
            boolean emergencyCommand = emergencyHandle || localBrakePipeKpa <= car.emergencyBpAbsoluteKpa || car.brakePipeDropRateKpaPerSec >= car.emergencyBpDropRateKpaPerS;
            double commandedBrakeCylinderKpa = 0.0;

            if (emergencyCommand) {
                commandedBrakeCylinderKpa = emergencyMax;
            } else if (notch < 0) {
                int maxBrake = Math.max(1, lead.getMaxBrakeNotchForSounds());
                double ratio = Math.min(1.0, Math.abs(notch) / (double) maxBrake);
                commandedBrakeCylinderKpa = serviceMax * ratio;
            }

            double currentKpa = car.brakeCylinder.gaugeKpa();
            if (emergencyCommand) {
                car.brakeCylinderMode = BrakeCylinderState.Mode.EMERGENCY;
            } else if (Math.abs(currentKpa - commandedBrakeCylinderKpa) <= car.lapDeadbandKpa) {
                car.brakeCylinderMode = BrakeCylinderState.Mode.LAP;
            } else if (currentKpa < commandedBrakeCylinderKpa) {
                car.brakeCylinderMode = BrakeCylinderState.Mode.APPLY;
            } else {
                car.brakeCylinderMode = BrakeCylinderState.Mode.RELEASE;
            }

            if (car.brakeCylinderMode == BrakeCylinderState.Mode.APPLY || car.brakeCylinderMode == BrakeCylinderState.Mode.EMERGENCY) {
                double area = car.brakeCylinderMode == BrakeCylinderState.Mode.EMERGENCY ? car.emergencyPortAreaM2 : car.applyPortAreaM2;
                double massFlowKgPerSec = OrificeFlow.massFlowKgPerS(mainReservoir.absPa(), car.brakeCylinder.absPa(), area, car.dischargeCoeff);
                double deltaMass = massFlowKgPerSec * deltaTimeSeconds;

                if (deltaMass > 0.0) {
                    mainReservoir.addMassKg(-deltaMass);
                    car.brakeCylinder.addMassKg(deltaMass);
                }
            } else if (car.brakeCylinderMode == BrakeCylinderState.Mode.RELEASE) {
                double massFlowKgPerSec = OrificeFlow.massFlowKgPerS(car.brakeCylinder.absPa(), PneumaticReservoir.atmosphericPressurePa, car.releasePortAreaM2, car.dischargeCoeff);
                double deltaMass = massFlowKgPerSec * deltaTimeSeconds;
                if (deltaMass > 0.0) {
                    car.brakeCylinder.addMassKg(-deltaMass);
                }
            }

            car.brakeCylinderKpa = car.brakeCylinder.gaugeKpa();
            car.mainReservoirKpa = mainReservoir.gaugeKpa();
        }

        int poweredCompressors = 0;
        for (CarState car : cars) {
            if (car.trainDefinition.hasCompressor() && car.linePowered) {
                poweredCompressors++;
            }
        }

        if (poweredCompressors <= 0) {
            compressorActive = false;
        } else if (mainReservoir.gaugeKpa() < pressureConfig.mainReservoirMinKpa()) {
            compressorActive = true;
        }

        if (compressorActive && poweredCompressors > 0) {
            mainReservoir.addGaugeKpa(compressorRateKpaPerSec * poweredCompressors * deltaTimeSeconds, pressureConfig.mainReservoirMaxKpa());
            if (mainReservoir.gaugeKpa() >= pressureConfig.mainReservoirMaxKpa()) {
                compressorActive = false;
            }
        }

        double mainReservoirKpa = mainReservoir.gaugeKpa();
        for (CarState car : cars) {
            car.mainReservoirKpa = mainReservoirKpa;
            car.compressorActive = compressorActive && car.trainDefinition.hasCompressor() && car.linePowered;
        }
    }

    private double computeTractiveForce(TrainEntity lead, int notch, double speedMs) {
        Vec3 railDir = lead.getRailDirection();
        double total = 0.0;
        totalLineCurrentA = 0.0;
        
        for (CarState car : cars) {
            double force = TrainPhysics.computeTractionForce(car.trainDefinition, notch, speedMs, car.massKg, car.weightTons(), lead.getReverser(), railDir, car.tractionCurrentA);
            total += force;
            car.lineCurrentA = TrainPhysics.estimateLineCurrent(car.trainDefinition, speedMs, force);
            totalLineCurrentA += car.lineCurrentA;
        }

        return total;
    }

    private double computeTotalBrakeForce(int notch) {
        double total = 0.0;
        TrainEntity lead = lead();
        int emergencyNotch = lead != null ? lead.getEmergencyBrakeNotch() : -1;
        for (CarState car : cars) {
            double force = TrainPhysics.computeBrakeForce(car.trainDefinition, car.brakeCylinderKpa, notch, car.massKg, car.weightTons(), emergencyNotch, car.brakeForcePerKpaN, car.brakeEfficiency, car.maxBrakeForceN);
            total += force;
        }

        totalBrakeForceN = total;
        return total;
    }

    private double computeTotalRollingResistance(double speedMs) {
        double total = 0.0;
        TrainEntity lead = lead();
        Vec3 railDir = lead != null ? lead.getRailDirection() : new Vec3(0.0, 0.0, 1.0);
        for (CarState car : cars) {
            total += TrainPhysics.computeRollingResistance(car.trainDefinition, speedMs, car.massKg, railDir);
        }

        return total;
    }

    private double computeTotalAerodynamicDrag(double speedMs) {
        double total = 0.0;
        for (CarState car : cars) {
            total += TrainPhysics.computeAeroDrag(car.trainDefinition, speedMs);
        }

        return total;
    }

    private boolean shouldHoldAtZero(double speedMs, double tractiveForceN, double gradeForceN, double brakeForceN) {
        if (Math.abs(speedMs) >= stopHoldSpeedMs) {
            return false;
        }

        TrainEntity lead = lead();
        double sinTheta = lead != null ? lead.getRailDirection().y : 0.0;
        double cosTheta = Math.sqrt(Math.max(0.0, 1.0 - sinTheta * sinTheta));
        double normalForce = totalMassKg * 9.80665 * cosTheta;
        double maxAdhesionForce = 0.30 * normalForce;
        double maxHoldForce = Math.min(Math.max(0.0, brakeForceN), maxAdhesionForce);
        double unbalancedAtStop = tractiveForceN - gradeForceN;
        return Math.abs(unbalancedAtStop) <= maxHoldForce;
    }

    public record Entry(TrainEntity train, boolean inverted) {}
}
