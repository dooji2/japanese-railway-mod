package com.dooji.jrm.train;

import com.dooji.jrm.entity.TrainEntity;
import net.minecraft.world.level.Level;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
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

    public static void clear(Level level) {
        if (level == null) {
            return;
        }

        consists.entrySet().removeIf(entry -> {
            TrainEntity lead = entry.getValue().lead();
            return lead == null || lead.level() != level;
        });

        consistsById.entrySet().removeIf(entry -> {
            TrainEntity lead = entry.getValue().lead();
            return lead == null || lead.level() != level;
        });

        Iterator<Map.Entry<UUID, List<PendingCar>>> pendingEntryIterator = pending.entrySet().iterator();
        while (pendingEntryIterator.hasNext()) {
            Map.Entry<UUID, List<PendingCar>> entry = pendingEntryIterator.next();
            entry.getValue().removeIf(car -> car.train == null || car.train.level() != level || car.train.isRemoved());
            if (entry.getValue().isEmpty()) {
                pendingEntryIterator.remove();
            }
        }
    }

    public static boolean couple(TrainEntity leading, TrainEntity trailing) {
        if (leading == null || trailing == null || leading == trailing) {
            return false;
        }

        TrainConsist leadConsist = getConsist(leading);
        TrainConsist trailConsist = getConsist(trailing);
        if (leadConsist != null && !leadConsist.isTail(leading)) {
            return false;
        }

        if (trailConsist != null && !trailConsist.isLead(trailing)) {
            return false;
        }

        if (leadConsist == null && trailConsist == null) {
            TrainConsist consist = new TrainConsist(List.of(leading, trailing));
            register(consist);
            return true;
        }

        if (leadConsist != null && trailConsist == null) {
            leadConsist.mergeTrailing(new TrainConsist(List.of(trailing)));
            register(leadConsist);
            return true;
        }

        if (leadConsist == null) {
            trailConsist.mergeLeading(new TrainConsist(List.of(leading)));
            register(trailConsist);
            return true;
        }

        if (leadConsist == trailConsist) {
            return false;
        }

        leadConsist.mergeTrailing(trailConsist);
        register(leadConsist);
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

    public static boolean registerPending(TrainEntity train, UUID leadId, int index, int totalCount) {
        if (train == null || leadId == null) {
            return false;
        }

        List<PendingCar> pendingCars = pending.computeIfAbsent(leadId, ignored -> new ArrayList<>());
        boolean updated = false;
        for (int i = 0; i < pendingCars.size(); i++) {
            PendingCar pendingCar = pendingCars.get(i);
            if (pendingCar.train == train) {
                pendingCars.set(i, new PendingCar(train, index, totalCount));
                updated = true;
                break;
            }
        }

        if (!updated) {
            pendingCars.add(new PendingCar(train, index, totalCount));
        }

        return rebuildPending(leadId);
    }

    private static void register(TrainConsist consist) {
        List<TrainEntity> trains = new ArrayList<>();
        for (TrainConsist.CarState car : consist.cars()) {
            trains.add(car.train);
        }

        consistsById.put(consist.consistId(), consist);
        for (TrainEntity train : trains) {
            train.setConsistId(consist.consistId());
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

        pendingCars.sort((firstPendingCar, secondPendingCar) -> {
            int firstIndex = firstPendingCar.index < 0 ? Integer.MAX_VALUE : firstPendingCar.index;
            int secondIndex = secondPendingCar.index < 0 ? Integer.MAX_VALUE : secondPendingCar.index;
            int compareIndex = Integer.compare(firstIndex, secondIndex);
            if (compareIndex != 0) {
                return compareIndex;
            }

            return firstPendingCar.train.getUUID().compareTo(secondPendingCar.train.getUUID());
        });

        List<TrainEntity> orderedTrains = new ArrayList<>(pendingCars.size());
        for (PendingCar pendingCar : pendingCars) {
            orderedTrains.add(pendingCar.train);
        }

        TrainConsist consist = new TrainConsist(orderedTrains);
        register(consist);
        return true;
    }

    private record PendingCar(TrainEntity train, int index, int totalCount) {}
}
