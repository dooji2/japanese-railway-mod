package com.dooji.jrm.train;

import com.dooji.jrm.entity.TrainEntity;
import com.dooji.jrm.entity.TrainBrakeState;
import com.dooji.jrm.entity.TrainControlState;
import com.dooji.jrm.entity.TrainEntityDataKeys;
import com.dooji.jrm.train.simulation.BrakeMode;
import com.dooji.jrm.train.simulation.BrakePipeModel;
import com.dooji.jrm.train.simulation.OrificeFlow;
import com.dooji.jrm.train.simulation.PneumaticReservoir;
import com.dooji.jrm.train.simulation.TrainPressureConfig;
import com.dooji.jrm.train.simulation.TrainPhysics;
import com.dooji.jrm.train.script.ServerTrainScriptRegistry;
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
        private TrainEntity train;
        private final TrainDefinition definition;
        private final double lengthMeters;
        private final double massKg;
        private final double brakeForcePerKpaN;
        private final double brakeEfficiency;
        private final double maxBrakeForceN;
        private final TrainPressureConfig pressure;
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
        private BrakeMode brakeCylinderMode = BrakeMode.RELEASE;
        private boolean compressorActive;
        private PneumaticReservoir brakeCylinder;
        private boolean inverted;

        public CarState(TrainEntity train, TrainDefinition definition, boolean inverted) {
            this.train = train;
            this.definition = definition;
            this.lengthMeters = definition.carLengthMeters();
            this.massKg = definition.carMassKg();
            this.brakeForcePerKpaN = definition.brakeForcePerKpaN();
            this.brakeEfficiency = definition.brakeEfficiency();
            this.maxBrakeForceN = definition.maxBrakeForcePerCarN();
            this.pressure = definition.pressure();
            this.bcVolumeM3 = definition.bcVolumeM3();
            this.applyPortAreaM2 = definition.applyPortAreaM2();
            this.releasePortAreaM2 = definition.releasePortAreaM2();
            this.emergencyPortAreaM2 = definition.emergencyPortAreaM2();
            this.dischargeCoeff = definition.dischargeCoeff();
            this.emergencyBpDropRateKpaPerS = definition.emergencyBpDropRateKpaPerS();
            this.emergencyBpAbsoluteKpa = definition.emergencyBpAbsoluteKpa();
            this.lapDeadbandKpa = definition.lapDeadbandKpa();
            TrainBrakeState brakes = train.brakes();
            this.brakeCylinderKpa = Math.max(0.0, brakes.getBrakeCylinderKpa());
            this.brakeCylinder = new PneumaticReservoir(this.bcVolumeM3, this.brakeCylinderKpa);
            this.compressorActive = brakes.isCompressorActive();
            this.inverted = inverted;
        }

        public TrainEntity train() {
            return train;
        }

        public TrainDefinition definition() {
            return definition;
        }

        public double massKg() {
            return massKg;
        }

        public double massTons() {
            return massKg / 1000.0;
        }

        public double sampleDistanceMeters() {
            return sampleDistanceMeters;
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

        public BrakeMode brakeCylinderMode() {
            return brakeCylinderMode;
        }

        public boolean compressorActive() {
            return compressorActive;
        }

        public double tractionCurrentA() {
            return tractionCurrentA;
        }

        public double lineCurrentA() {
            return lineCurrentA;
        }

        public boolean linePowered() {
            return linePowered;
        }

        public boolean inverted() {
            return inverted;
        }

        int consistSpeedSign() {
            TrainControlState control = train.control();
            int speedAxisSign = control.getDriveSign() * control.getForwardSign();
            return speedAxisSign * (inverted ? -1 : 1);
        }

        public TrainCouplerEnd consistFrontEnd() {
            return inverted ? TrainCouplerEnd.REAR : TrainCouplerEnd.FRONT;
        }

        public TrainCouplerEnd consistRearEnd() {
            return inverted ? TrainCouplerEnd.FRONT : TrainCouplerEnd.REAR;
        }

        public void setBrakeCylinderKpa(double pressureKpa) {
            brakeCylinderKpa = Math.max(0.0, pressureKpa);
            brakeCylinder.setGaugeKpa(brakeCylinderKpa);
        }

        public void setBrakePipeKpa(double pressureKpa) {
            brakePipeKpa = Math.max(0.0, pressureKpa);
        }

        public void setBrakePipeRefKpa(double pressureKpa) {
            brakePipeRefKpa = Math.max(0.0, pressureKpa);
        }

        public void setBrakePipeDropRateKpaPerSec(double dropRateKpaPerSec) {
            brakePipeDropRateKpaPerSec = dropRateKpaPerSec;
        }

        public void setMainReservoirKpa(double pressureKpa) {
            mainReservoirKpa = Math.max(0.0, pressureKpa);
        }

        public void setBrakeCylinderMode(BrakeMode mode) {
            brakeCylinderMode = mode == null ? BrakeMode.RELEASE : mode;
        }

        public void setCompressorActive(boolean active) {
            compressorActive = active;
        }

        public void setTractionCurrentA(double currentA) {
            tractionCurrentA = Math.max(0.0, currentA);
        }

        public void setLineCurrentA(double currentA) {
            lineCurrentA = Math.max(0.0, currentA);
        }

        public void setLinePowered(boolean powered) {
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
            TrainDefinition def = train.getDefinition();
            cars.add(new CarState(train, def, false));
        }

        controlLead = cars.isEmpty() ? null : cars.get(0).train;

        rebuildGeometry();
        initReservoirs();
    }

    public static TrainConsist createConsist(UUID consistId, List<Entry> orderedEntries) {
        TrainConsist consist = new TrainConsist(consistId);
        for (Entry entry : orderedEntries) {
            TrainEntity train = entry.train();
            TrainDefinition def = train.getDefinition();
            consist.cars.add(new CarState(train, def, entry.inverted()));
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

    public void setMainReservoirKpa(double pressureKpa) {
        mainReservoir.setGaugeKpa(Math.max(0.0, pressureKpa));
    }

    public void setCompressorActive(boolean active) {
        compressorActive = active;
    }

    public void setTotalLineCurrentA(double currentA) {
        totalLineCurrentA = Math.max(0.0, currentA);
    }

    public void setLastTractiveForceN(double forceN) {
        lastTractiveForceN = forceN;
    }

    boolean restoreCar(TrainEntity train) {
        for (CarState car : cars) {
            TrainEntity previous = car.train;
            if (previous.isRemoved() && previous.level() == train.level() && previous.getUUID().equals(train.getUUID())) {
                car.train = train;
                if (controlLead == previous) {
                    controlLead = train;
                }

                return true;
            }
        }

        return false;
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
        int index = indexOf(train);
        if (index < 0 || (index != 0 && index != cars.size() - 1)) {
            return false;
        }

        if (train != controlLead && controlLead.getSpeed() != 0.0) {
            TrainControlState control = train.control();
            int consistSpeedSign = cars.get(indexOf(controlLead)).consistSpeedSign();
            int localSpeedSign = consistSpeedSign * (cars.get(index).inverted() ? -1 : 1);
            control.setDriveSignLocal(control.getForwardSign() * localSpeedSign);
            control.setReverserLocal(controlLead.control().getReverser() == 0 ? 0 : localSpeedSign);
            train.data().set(TrainEntityDataKeys.dataReverser, control.getReverser());
            train.setSpeed(controlLead.getSpeed());
        }

        if (index != 0) {
            reverseOrder();
        }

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

    public boolean updatePhysics(TrainEntity lead, int notch, double deltaTimeSeconds) {
        if (cars.isEmpty()) {
            return false;
        }

        ServerTrainScriptRegistry.tickScripts(lead, deltaTimeSeconds);
        if (ServerTrainScriptRegistry.tickSimulation(lead, deltaTimeSeconds)) {
            applyStatesToEntities();
            return true;
        }

        ensureBrakePipe(lead.getDefinition());
        TrainPowerSystem.updateConsist(this, lead, notch, deltaTimeSeconds);
        double speedMs = lead.getSpeed() * 20.0;
        updateBrakePressures(lead, notch, speedMs, deltaTimeSeconds);

        double tractiveForce = computeTractiveForce(lead, notch, speedMs);
        lastTractiveForceN = tractiveForce;
        double brakeForceMag = computeTotalBrakeForce(notch, speedMs);
        double brakeForce;
        if (Math.abs(speedMs) > 1.0e-4) {
            brakeForce = Math.copySign(brakeForceMag, speedMs);
        } else {
            brakeForce = 0.0;
        }

        double rollingResistanceForce = computeTotalRollingResistance(speedMs);
        double aerodynamicDragForce = computeTotalAerodynamicDrag(speedMs);
        int consistSpeedSign = cars.get(indexOf(lead)).consistSpeedSign();

        double gradeForce = 0.0;
        for (CarState car : cars) {
            Vec3 railDir = car.train.getRailDirection();
            double localSpeedSign = consistSpeedSign * (car.inverted ? -1.0 : 1.0);
            gradeForce += TrainPhysics.computeGradeForce(car.massKg, railDir.y * localSpeedSign);
        }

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
        return false;
    }

    public void applyStatesToEntities() {
        TrainEntity lead = lead();
        double speed = lead != null ? lead.getSpeed() : 0.0;
        TrainControlState leadControl = lead != null ? lead.control() : null;
        boolean doorLeft = leadControl != null && leadControl.isDoorLeftTargetOpen();
        boolean doorRight = leadControl != null && leadControl.isDoorRightTargetOpen();
        boolean lights = leadControl != null && leadControl.areInteriorLightsOn() && leadControl.isLinePowered();
        boolean headLights = leadControl != null && leadControl.areHeadLightsOn();
        boolean tailLights = leadControl != null && leadControl.areTailLightsOn();
        boolean forward = leadControl == null || leadControl.getReverser() >= 0;
        boolean pantographRaised = cars.stream().anyMatch(car -> car.train.control().isPantographRaised());
        Vec3 leadDir = lead != null ? lead.getRailDirection() : new Vec3(0.0, 0.0, 1.0);
        for (int carIndex = 0; carIndex < cars.size(); carIndex++) {
            CarState car = cars.get(carIndex);
            car.train.setSpeed(speed);
            car.train.data().set(TrainEntityDataKeys.dataConsistPantographRaised, pantographRaised);
            car.train.brakes().applyConsistBrakeState(car);
            double lineCurrent = car.lineCurrentA;
            if (lead != null && car.train == lead) {
                lineCurrent = totalLineCurrentA;
            }

            TrainControlState carControl = car.train.control();
            carControl.setTractionCurrentA(car.tractionCurrentA);
            carControl.setLineCurrentA(lineCurrent);
            carControl.setLinePowered(car.linePowered);
            if (lead != null) {
                boolean invertDoors = leadDir.dot(car.train.getRailDirection()) < 0.0;
                carControl.setDoorLeftTarget(invertDoors ? doorRight : doorLeft);
                carControl.setDoorRightTarget(invertDoors ? doorLeft : doorRight);
                carControl.setInteriorLightsOn(lights && car.linePowered);
                carControl.setHeadLightsOn(headLights);
                carControl.setTailLightsOn(tailLights);
                applyLightFaces(carControl, car, carIndex, forward, headLights, tailLights);
            }
        }
    }

    private void applyLightFaces(TrainControlState control, CarState car, int carIndex, boolean forward, boolean headLights, boolean tailLights) {
        boolean powered = car.linePowered;
        boolean consistFront = carIndex == 0;
        boolean consistRear = carIndex == cars.size() - 1;
        boolean consistFrontHead = powered && headLights && forward;
        boolean consistRearHead = powered && headLights && !forward;
        boolean consistFrontTail = powered && tailLights && !forward;
        boolean consistRearTail = powered && tailLights && forward;
        boolean frontHead = false;
        boolean rearHead = false;
        boolean frontTail = false;
        boolean rearTail = false;

        if (consistFront) {
            if (car.inverted()) {
                rearHead |= consistFrontHead;
                rearTail |= consistFrontTail;
            } else {
                frontHead |= consistFrontHead;
                frontTail |= consistFrontTail;
            }
        }

        if (consistRear) {
            if (car.inverted()) {
                frontHead |= consistRearHead;
                frontTail |= consistRearTail;
            } else {
                rearHead |= consistRearHead;
                rearTail |= consistRearTail;
            }
        }

        control.setLightFaces(frontHead, rearHead, frontTail, rearTail);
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
        TrainDefinition def = lead != null ? lead.getDefinition() : cars.get(0).definition;
        double initialMainReservoirKpa = lead != null ? lead.brakes().getMainReservoirKpa() : def.pressure().mainReservoirMaxKpa();
        if (initialMainReservoirKpa <= 0.0) {
            initialMainReservoirKpa = def.pressure().mainReservoirMaxKpa();
        }

        double mainReservoirVolumeM3 = 0.0;
        for (CarState car : cars) {
            mainReservoirVolumeM3 += car.definition.mrVolumeM3();
        }

        mainReservoir = new PneumaticReservoir(mainReservoirVolumeM3, Math.max(0.0, initialMainReservoirKpa));
        compressorActive = lead != null && lead.brakes().isCompressorActive();
    }

    private void ensureBrakePipe(TrainDefinition def) {
        double pipeNormalKpa = Math.max(1.0, def.pressure().brakePipeNormalKpa());
        if (brakePipe == null || Math.abs(pipeNormalKpa - this.brakePipeNormalKpa) > 1.0e-3 || Math.abs(totalLengthMeters - pipeLengthMeters) > 1.0e-3) {
            this.brakePipeNormalKpa = pipeNormalKpa;
            pipeLengthMeters = totalLengthMeters;
            int nodes = Math.max(5, (int) Math.ceil(totalLengthMeters / 2.0));
            double seedPipeKpa = brakePipe != null ? brakePipe.headKpa() : pipeNormalKpa;
            brakePipe = new BrakePipeModel(totalLengthMeters, 0.032, nodes, seedPipeKpa);
        }
    }

    private void updateBrakePressures(TrainEntity lead, int notch, double speedMs, double deltaTimeSeconds) {
        TrainDefinition def = lead.getDefinition();
        TrainPressureConfig leadPressure = def.pressure();
        double pipeNormalKpa = Math.max(1.0, def.pressure().brakePipeNormalKpa());
        boolean emergencyHandle = notch <= lead.getEmergencyBrakeNotch();
        double speedKmh = Math.abs(speedMs) * 3.6;
        double targetPipeKpa = pipeNormalKpa;
        if (emergencyHandle) {
            targetPipeKpa = 0.0;
        } else if (def.brakeType() == 2 && notch < 0) {
            double ratio = def.brakeRatioForNotch(notch, speedKmh);
            double fullServicePipeKpa = Math.max(0.0, def.emergencyBpAbsoluteKpa() + 25.0);
            double servicePipeDropKpa = Math.max(1.0, pipeNormalKpa - fullServicePipeKpa);
            targetPipeKpa = pipeNormalKpa - servicePipeDropKpa * ratio;
        }

        if (def.brakeType() == 2 && !emergencyHandle) {
            double headKpa = brakePipe.headKpa();
            double pipeRateKpaPerSec = targetPipeKpa < headKpa ? 45.0 : 60.0;
            double maxDeltaKpa = pipeRateKpaPerSec * deltaTimeSeconds;
            double deltaKpa = Math.max(-maxDeltaKpa, Math.min(maxDeltaKpa, targetPipeKpa - headKpa));
            targetPipeKpa = headKpa + deltaKpa;
        }

        brakePipe.step(deltaTimeSeconds, targetPipeKpa);
        totalBrakeForceN = 0.0;

        for (CarState car : cars) {
            double localPipeKpa = brakePipe.localKpa(car.sampleDistanceMeters);
            if (!Double.isFinite(localPipeKpa) || !Double.isFinite(pipeNormalKpa)) {
                double resetPipeKpa = Math.max(0.0, targetPipeKpa);
                brakePipe.reset(resetPipeKpa);
                localPipeKpa = resetPipeKpa;
                car.lastBrakePipeKpa = resetPipeKpa;
            }

            car.brakePipeRefKpa = pipeNormalKpa;
            car.brakePipeKpa = localPipeKpa;
            if (Double.isNaN(car.lastBrakePipeKpa)) {
                car.lastBrakePipeKpa = localPipeKpa;
            }

            car.brakePipeDropRateKpaPerSec = (car.lastBrakePipeKpa - localPipeKpa) / deltaTimeSeconds;
            car.lastBrakePipeKpa = localPipeKpa;
            TrainPressureConfig pressure = car.pressure;
            double serviceMax = pressure.brakeCylinderServiceMaxKpa();
            double emergencyMax = pressure.brakeCylinderEmergencyMaxKpa();
            boolean emergencyCommand = emergencyHandle || localPipeKpa <= car.emergencyBpAbsoluteKpa || car.brakePipeDropRateKpaPerSec >= car.emergencyBpDropRateKpaPerS;
            boolean motorBrakeControl = car.definition.motorized() && car.definition.brakeType() != 2 && notch < 0 && !emergencyHandle;
            boolean motorBrakeCutsAir = motorBrakeControl && car.definition.brakeControlSystem() == 1 && speedKmh >= car.definition.brakeControlSpeedKmh();
            double targetBcKpa = 0.0;

            if (emergencyCommand) {
                targetBcKpa = emergencyMax;
            } else if (car.definition.brakeType() == 2) {
                double fullServicePipeKpa = Math.max(0.0, car.emergencyBpAbsoluteKpa + 25.0);
                double servicePipeDropKpa = Math.max(1.0, pipeNormalKpa - fullServicePipeKpa);
                double ratio = Math.min(1.0, Math.max(0.0, (pipeNormalKpa - localPipeKpa) / servicePipeDropKpa));
                targetBcKpa = serviceMax * ratio;
            } else if (notch < 0 && !motorBrakeCutsAir) {
                double ratio = car.definition.brakeRatioForNotch(notch, speedKmh);
                if (motorBrakeControl && car.definition.brakeControlSystem() == 2 && speedKmh >= car.definition.brakeControlSpeedKmh()) {
                    double dynamicDecel = 0.5 * (car.definition.maxAccelKmhPerSec() + car.definition.serviceBrakeDecelKmhPerSec());
                    ratio *= Math.max(0.0, car.definition.serviceBrakeDecelKmhPerSec() - dynamicDecel) / Math.max(1.0e-6, car.definition.serviceBrakeDecelKmhPerSec());
                }

                targetBcKpa = serviceMax * ratio;
            }

            double currentKpa = car.brakeCylinder.gaugeKpa();
            if (emergencyCommand) {
                car.brakeCylinderMode = BrakeMode.EMERGENCY;
            } else if (Math.abs(currentKpa - targetBcKpa) <= car.lapDeadbandKpa) {
                car.brakeCylinderMode = BrakeMode.LAP;
            } else if (currentKpa < targetBcKpa) {
                car.brakeCylinderMode = BrakeMode.APPLY;
            } else {
                car.brakeCylinderMode = BrakeMode.RELEASE;
            }

            if (car.brakeCylinderMode == BrakeMode.APPLY || car.brakeCylinderMode == BrakeMode.EMERGENCY) {
                double area = car.brakeCylinderMode == BrakeMode.EMERGENCY ? car.emergencyPortAreaM2 : car.applyPortAreaM2;
                double massFlowKgPerSec = OrificeFlow.massFlowKgPerS(mainReservoir.absPa(), car.brakeCylinder.absPa(), area, car.dischargeCoeff);
                double deltaMass = massFlowKgPerSec * deltaTimeSeconds;

                if (deltaMass > 0.0) {
                    mainReservoir.addMassKg(-deltaMass);
                    car.brakeCylinder.addMassKg(deltaMass);
                }
            } else if (car.brakeCylinderMode == BrakeMode.RELEASE) {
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
            if (car.definition.hasCompressor() && car.linePowered) {
                poweredCompressors++;
            }
        }

        if (poweredCompressors <= 0) {
            compressorActive = false;
        } else if (mainReservoir.gaugeKpa() < leadPressure.mainReservoirMinKpa()) {
            compressorActive = true;
        }

        if (compressorActive && poweredCompressors > 0) {
            mainReservoir.addGaugeKpa(compressorRateKpaPerSec * poweredCompressors * deltaTimeSeconds, leadPressure.mainReservoirMaxKpa());
            if (mainReservoir.gaugeKpa() >= leadPressure.mainReservoirMaxKpa()) {
                compressorActive = false;
            }
        }

        double mainReservoirKpa = mainReservoir.gaugeKpa();
        for (CarState car : cars) {
            car.mainReservoirKpa = mainReservoirKpa;
            car.compressorActive = compressorActive && car.definition.hasCompressor() && car.linePowered;
        }
    }

    private double computeTractiveForce(TrainEntity lead, int notch, double speedMs) {
        double total = 0.0;
        totalLineCurrentA = 0.0;

        for (CarState car : cars) {
            int powerNotch = !car.definition.decelCurves().isEmpty() && car.brakeCylinderMode == BrakeMode.EMERGENCY ? 0 : notch;
            double force = TrainPhysics.computeTractionForce(
                    car.definition, powerNotch, speedMs, car.massKg,
                    car.massTons(), lead.control().getReverser(), car.train.getRailDirection(), car.tractionCurrentA
            );
            total += force;
            car.lineCurrentA = TrainPhysics.estimateLineCurrent(car.definition, speedMs, force);
            totalLineCurrentA += car.lineCurrentA;
        }

        return total;
    }

    private double computeTotalBrakeForce(int notch, double speedMs) {
        double total = 0.0;
        TrainEntity lead = lead();
        int emergencyNotch = lead != null ? lead.getEmergencyBrakeNotch() : -1;
        for (CarState car : cars) {
            int brakeNotch = !car.definition.decelCurves().isEmpty() && car.brakeCylinderMode == BrakeMode.EMERGENCY ? emergencyNotch : notch;
            double force = TrainPhysics.computeBrakeForce(
                    car.definition, car.brakeCylinderKpa, speedMs, brakeNotch, car.massKg,
                    car.massTons(), emergencyNotch, car.brakeForcePerKpaN, car.brakeEfficiency,
                    car.maxBrakeForceN, car.train.getRailDirection()
            );

            force += TrainPhysics.computeMotorBrakeForce(car.definition, brakeNotch, speedMs, car.massKg, emergencyNotch, car.train.getRailDirection(), force);
            total += force;
        }

        totalBrakeForceN = total;
        return total;
    }

    private double computeTotalRollingResistance(double speedMs) {
        double total = 0.0;
        for (CarState car : cars) {
            total += TrainPhysics.computeRollingResistance(car.definition, speedMs, car.massKg, car.train.getRailDirection());
        }

        return total;
    }

    private double computeTotalAerodynamicDrag(double speedMs) {
        double total = 0.0;
        for (int i = 0; i < cars.size(); i++) {
            int exposedEnds = (i == 0 ? 1 : 0) + (i == cars.size() - 1 ? 1 : 0);
            total += TrainPhysics.computeAeroDrag(cars.get(i).definition, speedMs, exposedEnds);
        }

        return total;
    }

    private boolean shouldHoldAtZero(double speedMs, double tractiveForceN, double gradeForceN, double brakeForceN) {
        if (Math.abs(speedMs) >= stopHoldSpeedMs) {
            return false;
        }

        double maxAdhesionForce = 0.0;
        for (CarState car : cars) {
            maxAdhesionForce += car.definition.staticFriction() * TrainPhysics.normalForce(car.massKg, car.train.getRailDirection());
        }

        double maxHoldForce = Math.min(Math.max(0.0, brakeForceN), maxAdhesionForce);
        double unbalancedAtStop = tractiveForceN - gradeForceN;
        return Math.abs(unbalancedAtStop) <= maxHoldForce;
    }

    public record Entry(TrainEntity train, boolean inverted) {}
}
