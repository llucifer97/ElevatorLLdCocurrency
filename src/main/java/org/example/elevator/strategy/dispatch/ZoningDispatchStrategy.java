package org.example.elevator.strategy.dispatch;

import org.example.elevator.model.ElevatorSnapshot;
import org.example.elevator.model.ElevatorState;
import org.example.elevator.model.HallCall;

import java.util.List;
import java.util.Map;

/**
 * Zoning dispatch strategy — statically partitions floors among elevators.
 *
 * <p>Each elevator is assigned a floor range (zone). When a hall call comes in,
 * the strategy checks which elevator's zone covers that floor and assigns it.
 *
 * <p>Example zones for a 10-floor building with 3 elevators:
 * <pre>
 *   E-1 → floors 1-4
 *   E-2 → floors 5-7
 *   E-3 → floors 8-10
 * </pre>
 *
 * <p>If the zoned elevator is OUT_OF_SERVICE or in MAINTENANCE, the strategy
 * falls back to {@link NearestCarDispatchStrategy} to ensure the call is still
 * served. This graceful degradation prevents a single elevator failure from
 * making an entire floor range unreachable.
 */
public final class ZoningDispatchStrategy implements DispatchStrategy {

    private final Map<String, int[]> zones; // elevatorId -> [minFloor, maxFloor]
    private final DispatchStrategy fallback;

    /**
     * @param zones map of elevatorId to [minFloor, maxFloor] inclusive range.
     *              Zones should cover all floors; gaps fall through to the fallback.
     */
    public ZoningDispatchStrategy(Map<String, int[]> zones) {
        this.zones = zones;
        this.fallback = new NearestCarDispatchStrategy();
    }

    @Override
    public String selectElevator(HallCall call, List<ElevatorSnapshot> elevators) {
        // Try to find the elevator whose zone covers the call floor
        for (ElevatorSnapshot snapshot : elevators) {
            int[] range = zones.get(snapshot.getElevatorId());
            if (range != null
                    && call.getFloor() >= range[0]
                    && call.getFloor() <= range[1]
                    && snapshot.getState() != ElevatorState.OUT_OF_SERVICE
                    && snapshot.getState() != ElevatorState.MAINTENANCE) {
                return snapshot.getElevatorId();
            }
        }
        // Zoned elevator unavailable — fall back to nearest car
        return fallback.selectElevator(call, elevators);
    }
}
