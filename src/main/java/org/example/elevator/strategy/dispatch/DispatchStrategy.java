package org.example.elevator.strategy.dispatch;

import org.example.elevator.model.ElevatorSnapshot;
import org.example.elevator.model.HallCall;

import java.util.List;

/**
 * Bank-level dispatch strategy — decides which elevator should serve a hall call.
 *
 * <p>Receives immutable {@link ElevatorSnapshot}s so it never touches live elevator
 * state. Implementations must be pure functions: given the same inputs, return the
 * same result. This makes them trivially unit-testable with hand-crafted snapshots.
 *
 * <p>New strategies can be added as new classes without modifying existing code (OCP).
 * The Dispatcher depends only on this interface.
 *
 * @see NearestCarDispatchStrategy
 * @see LeastLoadedDispatchStrategy
 * @see ZoningDispatchStrategy
 */
public interface DispatchStrategy {

    /**
     * Selects the best elevator to serve the given hall call.
     *
     * @param call      the hall call to serve (floor + direction)
     * @param elevators immutable snapshots of all available (non-OOS, non-maintenance) elevators
     * @return the elevatorId of the chosen elevator
     * @throws IllegalStateException if no elevators are available
     */
    String selectElevator(HallCall call, List<ElevatorSnapshot> elevators);
}
