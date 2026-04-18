package org.example.elevator.strategy.dispatch;

import org.example.elevator.model.ElevatorSnapshot;
import org.example.elevator.model.HallCall;

import java.util.Comparator;
import java.util.List;

/**
 * Least Loaded dispatch strategy.
 *
 * <p>Picks the elevator with the fewest pending stops, distributing load evenly
 * across the bank. Ties are broken by distance to the call floor (closer wins).
 *
 * <p>This strategy is good for high-traffic scenarios where balancing workload
 * matters more than minimizing travel distance for any single call.
 */
public final class LeastLoadedDispatchStrategy implements DispatchStrategy {

    @Override
    public String selectElevator(HallCall call, List<ElevatorSnapshot> elevators) {
        return elevators.stream()
                .min(Comparator
                        // Primary: fewest pending stops (least busy elevator)
                        .<ElevatorSnapshot>comparingInt(s -> s.getPendingStops().size())
                        // Tiebreaker: closest to the call floor
                        .thenComparingInt(s -> Math.abs(s.getCurrentFloor() - call.getFloor())))
                .map(ElevatorSnapshot::getElevatorId)
                .orElseThrow(() -> new IllegalStateException("No available elevators"));
    }
}
