package org.example.elevator.strategy.elevator;

import org.example.elevator.model.ElevatorSnapshot;

import java.util.NavigableSet;
import java.util.OptionalInt;

/**
 * First-Come-First-Served scheduling: always serves the lowest-numbered pending
 * stop first. Simple but suboptimal — the elevator may zigzag between floors.
 *
 * <p>Note: Because pendingStops is a sorted set (ConcurrentSkipListSet), first()
 * returns the lowest floor number, not the insertion order. True insertion-order
 * FCFS would require a LinkedHashSet, but sorted-set FCFS is a common simplification
 * in LLD interviews.
 */
public final class FcfsSchedulingStrategy implements ElevatorSchedulingStrategy {

    @Override
    public OptionalInt nextStop(ElevatorSnapshot snapshot, NavigableSet<Integer> pendingStops) {
        if (pendingStops.isEmpty()) {
            return OptionalInt.empty();
        }
        return OptionalInt.of(pendingStops.first());
    }
}
