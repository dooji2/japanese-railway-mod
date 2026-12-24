package com.dooji.jrm.train;

import com.dooji.jrm.entity.TrainEntity;
import net.minecraft.util.Mth;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

public class TrainConsistManager {
    private static final Map<UUID, TrainConsist> consists = new HashMap<>();
    private static final Map<UUID, TrainConsist> consistsById = new HashMap<>();
    private static final Map<UUID, List<PendingCar>> pending = new HashMap<>();

    public static TrainConsist getConsist(TrainEntity train) {
        return train == null ? null : consists.get(train.getUUID());
    }

    public static boolean hasConsist(TrainEntity train) {
        return getConsist(train) != null;
    }

    public static UUID getConsistId(TrainEntity train) {
        TrainConsist consist = getConsist(train);
        if (consist != null) {
            return consist.consistId();
        }

        return train.getConsistId();
    }

    public static TrainEntity getLead(Level level, UUID consistId) {
        if (level == null || consistId == null) {
            return null;
        }

        TrainConsist consist = consistsById.get(consistId);
        if (consist == null) {
            return null;
        }

        TrainEntity lead = consist.lead();
        if (lead == null || lead.level() != level || lead.isRemoved()) {
            return null;
        }

        return lead;
    }

    public static void clear() {
        consists.clear();
        consistsById.clear();
        pending.clear();
    }

    public static void clear(Level level) {
        if (level == null) {
            return;
        }

        consists.entrySet().removeIf(entry -> {
            TrainEntity lead = entry.getValue().lead();
            return lead == null || lead.level() == level || lead.isRemoved();
        });

        consistsById.entrySet().removeIf(entry -> {
            TrainEntity lead = entry.getValue().lead();
            return lead == null || lead.level() == level || lead.isRemoved();
        });

        Iterator<Map.Entry<UUID, List<PendingCar>>> pendingEntryIterator = pending.entrySet().iterator();
        while (pendingEntryIterator.hasNext()) {
            Map.Entry<UUID, List<PendingCar>> entry = pendingEntryIterator.next();
            entry.getValue().removeIf(car -> car.train() == null || car.train().level() == level || car.train().isRemoved());
            if (entry.getValue().isEmpty()) {
                pendingEntryIterator.remove();
            }
        }
    }

    public static boolean couple(TrainEntity firstTrain, TrainCouplerEnd firstEnd, TrainEntity secondTrain, TrainCouplerEnd secondEnd) {
        if (firstTrain == null || secondTrain == null || firstTrain == secondTrain || firstEnd == null || secondEnd == null) {
            return false;
        }

        TrainConsist firstConsist = getConsist(firstTrain);
        TrainConsist secondConsist = getConsist(secondTrain);
        if (firstConsist != null && secondConsist != null && firstConsist == secondConsist) {
            return false;
        }

        JoinPart leftPart = orientForJoin(firstTrain, firstEnd, true);
        JoinPart rightPart = orientForJoin(secondTrain, secondEnd, false);
        if (leftPart == null || rightPart == null) {
            return false;
        }

        List<TrainConsist.Entry> mergedEntries = new ArrayList<>(leftPart.entries.size() + rightPart.entries.size());
        mergedEntries.addAll(leftPart.entries);
        mergedEntries.addAll(rightPart.entries);
        UUID consistId = leftPart.consistId != null ? leftPart.consistId : (rightPart.consistId != null ? rightPart.consistId : firstTrain.getConsistId());
        TrainConsist leadConsist = TrainConsist.createConsist(consistId, mergedEntries);
        leadConsist.restoreLead(firstConsist != null ? firstConsist.lead() : firstTrain);
        register(leadConsist);
        snapConsist(leadConsist);
        return true;
    }

    public static boolean setLead(TrainEntity train) {
        TrainConsist consist = getConsist(train);
        if (consist == null) {
            return false;
        }

        if (!consist.setLead(train)) {
            return false;
        }

        register(consist);
        return true;
    }

    public static boolean uncouple(TrainEntity train, TrainCouplerEnd end) {
        if (train == null || end == null) {
            return false;
        }

        TrainConsist consist = getConsist(train);
        if (consist == null) {
            return false;
        }

        List<TrainConsist.Entry> entries = consist.entries();
        int index = consist.indexOf(train);
        if (index < 0 || entries.size() < 2) {
            return false;
        }

        TrainConsist.Entry entry = entries.get(index);
        int splitIndex;
        if (frontEnd(entry) == end) {
            splitIndex = index;
        } else if (rearEnd(entry) == end) {
            splitIndex = index + 1;
        } else {
            return false;
        }

        if (splitIndex <= 0 || splitIndex >= entries.size()) {
            return false;
        }

        TrainEntity previousLead = consist.lead();
        unregister(consist);

        restoreSegment(entries.subList(0, splitIndex), previousLead, consist.consistId());
        restoreSegment(entries.subList(splitIndex, entries.size()), previousLead, consist.consistId());
        return true;
    }

    public static boolean registerPending(TrainEntity train, UUID leadId, int index, int totalCount, boolean inverted) {
        if (train == null || leadId == null) {
            return false;
        }

        TrainConsist consist = getConsist(train);
        if (consist != null) {
            if (consist.indexOf(train) >= 0) {
                return true;
            }

            if (!consist.restoreCar(train)) {
                return false;
            }

            register(consist);
            return true;
        }

        List<PendingCar> pendingCars = pending.computeIfAbsent(leadId, ignored -> new ArrayList<>());
        boolean updated = false;
        for (int i = 0; i < pendingCars.size(); i++) {
            PendingCar pendingCar = pendingCars.get(i);
            if (pendingCar.train == train) {
                pendingCars.set(i, new PendingCar(train, index, totalCount, inverted));
                updated = true;
                break;
            }
        }

        if (!updated) {
            pendingCars.add(new PendingCar(train, index, totalCount, inverted));
        }

        boolean rebuilt = rebuildPending(leadId);
        if (rebuilt) {
            pending.remove(leadId);
        }

        return rebuilt;
    }

    public static void onTrainRemoved(TrainEntity train) {
        if (train == null || train.level() == null) {
            return;
        }

        TrainConsist consist = getConsist(train);
        if (consist == null) {
            return;
        }

        List<TrainConsist.Entry> entries = consist.entries();
        int removedIndex = consist.indexOf(train);
        unregister(consist);
        if (removedIndex < 0) {
            return;
        }

        List<TrainConsist.Entry> leadingSegment = new ArrayList<>();
        for (int i = 0; i < removedIndex; i++) {
            TrainConsist.Entry entry = entries.get(i);
            if (entry.train() != null && !entry.train().isRemoved()) {
                leadingSegment.add(entry);
            }
        }

        List<TrainConsist.Entry> trailingSegment = new ArrayList<>();
        for (int i = removedIndex + 1; i < entries.size(); i++) {
            TrainConsist.Entry entry = entries.get(i);
            if (entry.train() != null && !entry.train().isRemoved()) {
                trailingSegment.add(entry);
            }
        }

        TrainEntity previousLead = consist.lead();
        boolean leadInLeadingSegment = containsTrain(leadingSegment, previousLead);
        boolean leadInTrailingSegment = containsTrain(trailingSegment, previousLead);

        if (leadingSegment.size() >= 2) {
            UUID nextId = leadInTrailingSegment && !leadInLeadingSegment ? UUID.randomUUID() : consist.consistId();
            TrainConsist nextConsist = TrainConsist.createConsist(nextId, leadingSegment);
            nextConsist.restoreLead(leadInLeadingSegment ? previousLead : leadingSegment.get(0).train());
            register(nextConsist);
            snapConsist(nextConsist);
        } else if (leadingSegment.size() == 1) {
            leadingSegment.get(0).train().setConsistId(null);
        }

        if (trailingSegment.size() >= 2) {
            UUID nextId = leadInTrailingSegment ? consist.consistId() : UUID.randomUUID();
            TrainConsist nextConsist = TrainConsist.createConsist(nextId, trailingSegment);
            nextConsist.restoreLead(leadInTrailingSegment ? previousLead : trailingSegment.get(0).train());
            register(nextConsist);
            snapConsist(nextConsist);
        } else if (trailingSegment.size() == 1) {
            trailingSegment.get(0).train().setConsistId(null);
        }
    }

    public static void advanceConsist(TrainConsist consist, double travelDelta) {
        if (consist == null) {
            return;
        }

        List<TrainConsist.CarState> cars = consist.mutableCars();
        if (cars.isEmpty()) {
            return;
        }

        TrainEntity lead = consist.lead();
        if (lead == null || lead.isRemoved()) {
            return;
        }

        lead.rail().shiftAlongRail(travelDelta, true);
        for (int i = 1; i < cars.size(); i++) {
            TrainConsist.CarState previousCar = cars.get(i - 1);
            TrainConsist.CarState currentCar = cars.get(i);
            if (previousCar.train() == null || currentCar.train() == null || previousCar.train().isRemoved() || currentCar.train().isRemoved()) {
                return;
            }

            snapTrailingTrain(previousCar, currentCar, travelDelta);
        }
    }

    public static void register(TrainConsist consist) {
        List<TrainConsist.CarState> cars = consist.cars();
        Set<UUID> replacedConsistIds = new HashSet<>();
        for (TrainConsist.CarState car : cars) {
            TrainConsist oldConsist = consists.get(car.train().getUUID());
            if (oldConsist != null && oldConsist != consist) {
                replacedConsistIds.add(oldConsist.consistId());
            }
        }

        for (UUID replacedConsistId : replacedConsistIds) {
            consistsById.remove(replacedConsistId);
        }

        consistsById.put(consist.consistId(), consist);
        for (int i = 0; i < cars.size(); i++) {
            TrainConsist.CarState car = cars.get(i);
            TrainEntity train = car.train();
            train.setConsistId(consist.consistId());
            train.setCoupledTrain(car.consistFrontEnd(), i == 0 ? null : cars.get(i - 1).train());
            train.setCoupledTrain(car.consistRearEnd(), i == cars.size() - 1 ? null : cars.get(i + 1).train());
            consists.put(train.getUUID(), consist);
        }
    }

    private static boolean rebuildPending(UUID leadId) {
        List<PendingCar> pendingCars = pending.get(leadId);
        if (pendingCars == null || pendingCars.isEmpty()) {
            return false;
        }

        pendingCars.removeIf(pendingCar -> pendingCar.train == null || pendingCar.train.isRemoved());
        if (pendingCars.isEmpty()) {
            pending.remove(leadId);
            return false;
        }

        boolean hasLead = false;
        for (PendingCar pendingCar : pendingCars) {
            if (leadId.equals(pendingCar.train.getUUID())) {
                hasLead = true;
                break;
            }
        }

        if (!hasLead) {
            return false;
        }

        int expectedCount = 1;
        for (PendingCar pendingCar : pendingCars) {
            expectedCount = Math.max(expectedCount, pendingCar.totalCount);
        }

        if (pendingCars.size() < expectedCount) {
            return false;
        }

        pendingCars.sort((firstCar, secondCar) -> {
            int firstIndex = firstCar.index < 0 ? Integer.MAX_VALUE : firstCar.index;
            int secondIndex = secondCar.index < 0 ? Integer.MAX_VALUE : secondCar.index;
            int compareIndex = Integer.compare(firstIndex, secondIndex);
            if (compareIndex != 0) {
                return compareIndex;
            }

            return firstCar.train.getUUID().compareTo(secondCar.train.getUUID());
        });

        List<TrainConsist.Entry> orderedEntries = new ArrayList<>(pendingCars.size());
        for (PendingCar pendingCar : pendingCars) {
            orderedEntries.add(new TrainConsist.Entry(pendingCar.train, pendingCar.inverted));
        }

        TrainEntity leadTrain = null;
        for (PendingCar pendingCar : pendingCars) {
            if (leadId.equals(pendingCar.train.getUUID())) {
                leadTrain = pendingCar.train;
                break;
            }
        }

        TrainConsist consist = TrainConsist.createConsist(orderedEntries.isEmpty() ? null : orderedEntries.get(0).train().getConsistId(), orderedEntries);
        consist.restoreLead(leadTrain);
        register(consist);
        snapConsist(consist);
        return true;
    }

    private static boolean containsTrain(List<TrainConsist.Entry> entries, TrainEntity train) {
        if (train == null) {
            return false;
        }

        for (TrainConsist.Entry entry : entries) {
            if (entry.train() == train) {
                return true;
            }
        }

        return false;
    }

    private static void unregister(TrainConsist consist) {
        if (consist == null) {
            return;
        }

        List<TrainConsist.CarState> cars = consist.cars();
        TrainEntity lead = consist.lead();
        double consistSpeed = lead.getSpeed() * cars.get(consist.indexOf(lead)).consistSpeedSign();
        for (TrainConsist.CarState car : cars) {
            car.train().setSpeed(consistSpeed * car.consistSpeedSign());
            consists.remove(car.train().getUUID());
        }

        consistsById.remove(consist.consistId());
    }

    private static void restoreSegment(List<TrainConsist.Entry> entries, TrainEntity previousLead, UUID originalConsistId) {
        if (entries == null || entries.isEmpty()) {
            return;
        }

        if (entries.size() == 1) {
            entries.get(0).train().setConsistId(null);
            return;
        }

        boolean leadInSegment = containsTrain(entries, previousLead);
        UUID consistId = leadInSegment ? originalConsistId : UUID.randomUUID();
        TrainConsist nextConsist = TrainConsist.createConsist(consistId, List.copyOf(entries));
        nextConsist.restoreLead(leadInSegment ? previousLead : entries.get(0).train());
        register(nextConsist);
    }

    private static void snapConsist(TrainConsist consist) {
        if (consist == null) {
            return;
        }

        List<TrainConsist.CarState> cars = consist.mutableCars();
        for (int i = 1; i < cars.size(); i++) {
            snapTrailingTrain(cars.get(i - 1), cars.get(i), 0.0);
        }
    }

    private static void snapTrailingTrain(TrainConsist.CarState previousCar, TrainConsist.CarState currentCar, double travelDelta) {
        TrainEntity previousTrain = previousCar != null ? previousCar.train() : null;
        TrainEntity currentTrain = currentCar != null ? currentCar.train() : null;
        if (previousTrain == null || currentTrain == null || previousTrain.level() != currentTrain.level()) {
            return;
        }

        int iterations = 8;
        double maxCorrection = 0.25 + Math.abs(travelDelta) / iterations;
        boolean trackMovement = Math.abs(travelDelta) > 1.0e-6;
        for (int iteration = 0; iteration < iterations; iteration++) {
            Vec3 desiredCouplerPosition = previousTrain.getCouplerPosition(previousCar.consistRearEnd());
            Vec3 currentCouplerPosition = currentTrain.getCouplerPosition(currentCar.consistFrontEnd());
            Vec3 couplerAxis = currentTrain.getCouplerAxis(currentCar.consistFrontEnd());
            if (couplerAxis.lengthSqr() <= 1.0e-9) {
                break;
            }

            couplerAxis = couplerAxis.normalize();
            double correction = desiredCouplerPosition.subtract(currentCouplerPosition).dot(couplerAxis);
            if (Math.abs(correction) <= 1.0e-4) {
                break;
            }

            currentTrain.rail().shiftAlongRailProjected(Mth.clamp(correction, -maxCorrection, maxCorrection), currentCar.consistFrontEnd(), couplerAxis, trackMovement);
        }
    }

    private static JoinPart orientForJoin(TrainEntity train, TrainCouplerEnd selectedEnd, boolean selectedEndAtRear) {
        TrainConsist consist = getConsist(train);
        if (consist == null) {
            boolean inverted = selectedEndAtRear ? selectedEnd == TrainCouplerEnd.FRONT : selectedEnd == TrainCouplerEnd.REAR;
            return new JoinPart(List.of(new TrainConsist.Entry(train, inverted)), train.getConsistId());
        }

        List<TrainConsist.Entry> entries = consist.entries();
        int index = consist.indexOf(train);
        if (index < 0) {
            return null;
        }

        boolean keepOrientation;
        if (selectedEndAtRear) {
            if (index == entries.size() - 1 && rearEnd(entries.get(entries.size() - 1)) == selectedEnd) {
                keepOrientation = true;
            } else if (index == 0 && frontEnd(entries.get(0)) == selectedEnd) {
                keepOrientation = false;
            } else {
                return null;
            }
        } else {
            if (index == 0 && frontEnd(entries.get(0)) == selectedEnd) {
                keepOrientation = true;
            } else if (index == entries.size() - 1 && rearEnd(entries.get(entries.size() - 1)) == selectedEnd) {
                keepOrientation = false;
            } else {
                return null;
            }
        }

        return new JoinPart(keepOrientation ? entries : reverseEntries(entries), consist.consistId());
    }

    private static List<TrainConsist.Entry> reverseEntries(List<TrainConsist.Entry> entries) {
        List<TrainConsist.Entry> reversed = new ArrayList<>(entries.size());
        for (int index = entries.size() - 1; index >= 0; index--) {
            TrainConsist.Entry entry = entries.get(index);
            reversed.add(new TrainConsist.Entry(entry.train(), !entry.inverted()));
        }

        return reversed;
    }

    private static TrainCouplerEnd frontEnd(TrainConsist.Entry entry) {
        return entry.inverted() ? TrainCouplerEnd.REAR : TrainCouplerEnd.FRONT;
    }

    private static TrainCouplerEnd rearEnd(TrainConsist.Entry entry) {
        return entry.inverted() ? TrainCouplerEnd.FRONT : TrainCouplerEnd.REAR;
    }

    private record PendingCar(TrainEntity train, int index, int totalCount, boolean inverted) {}
    private record JoinPart(List<TrainConsist.Entry> entries, UUID consistId) {}
}
