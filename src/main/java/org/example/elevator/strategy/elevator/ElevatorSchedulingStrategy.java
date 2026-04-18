package org.example.elevator.strategy.elevator;

import org.example.elevator.model.ElevatorSnapshot;

import java.util.NavigableSet;
import java.util.OptionalInt;

/**
 * Per-elevator scheduling strategy — decides which floor a single elevator
 * should visit next from its set of pending stops.
 *
 * <p>Implementations must be pure functions on the snapshot + pending stops.
 * They must not modify any external state, making them trivially unit-testable.
 *
 * <p>New strategies can be added without modifying any existing code (OCP).
 *
 * @see org.example.elevator.strategy.elevator.FcfsSchedulingStrategy
 * @see org.example.elevator.strategy.elevator.LookSchedulingStrategy
 */
public interface ElevatorSchedulingStrategy {

    /**
     * Given the elevator's current state and its pending stop requests,
     * returns the next floor to visit.
     *
     * @param snapshot     immutable view of the elevator's current state
     * @param pendingStops the set of floors this elevator needs to visit
     *                     (NavigableSet for directional lookups like ceiling/floor)
     * @return the next floor to go to, or empty if the elevator should idle
     */
    OptionalInt nextStop(ElevatorSnapshot snapshot, NavigableSet<Integer> pendingStops);
}
