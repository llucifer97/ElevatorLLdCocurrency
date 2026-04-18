package org.example.elevator.strategy.elevator;

import org.example.elevator.model.Direction;
import org.example.elevator.model.ElevatorSnapshot;

import java.util.NavigableSet;
import java.util.OptionalInt;

/**
 * LOOK scheduling algorithm (elevator algorithm / SCAN variant).
 *
 * <p>The LOOK algorithm works like a real elevator:
 * <ol>
 *   <li>Continue moving in the current direction, serving all stops along the way</li>
 *   <li>Only reverse direction when there are no more stops ahead in the current direction</li>
 * </ol>
 *
 * <p>This is called "LOOK" (not SCAN) because it doesn't travel to the end of the
 * shaft — it only goes as far as the farthest request in each direction, then reverses.
 *
 * <h3>Algorithm detail</h3>
 * <ul>
 *   <li>If moving UP (or NONE/idle): pick the nearest stop at or above current floor
 *       using {@code ceiling(current)}. If none exists above, reverse — pick the
 *       nearest stop below using {@code lower(current)}.</li>
 *   <li>If moving DOWN: pick the nearest stop at or below current floor using
 *       {@code floor(current)}. If none exists below, reverse — pick the nearest
 *       stop above using {@code higher(current)}.</li>
 * </ul>
 *
 * <p>This relies on {@link NavigableSet} operations (ceiling, floor, higher, lower)
 * which is why pendingStops must be a NavigableSet (ConcurrentSkipListSet).
 */
public final class LookSchedulingStrategy implements ElevatorSchedulingStrategy {

    @Override
    public OptionalInt nextStop(ElevatorSnapshot snapshot, NavigableSet<Integer> pendingStops) {
        if (pendingStops.isEmpty()) {
            return OptionalInt.empty();
        }

        int current = snapshot.getCurrentFloor();
        Direction dir = snapshot.getDirection();

        // When idle (NONE) or moving UP: prefer to continue upward
        if (dir == Direction.UP || dir == Direction.NONE) {
            // ceiling(current) = smallest element >= current (next stop at or above)
            Integer next = pendingStops.ceiling(current);
            if (next == null) {
                // No stops above — reverse: pick highest stop below current floor
                next = pendingStops.lower(current);
            }
            if (next != null) return OptionalInt.of(next);
        }

        // When moving DOWN: prefer to continue downward
        if (dir == Direction.DOWN) {
            // floor(current) = largest element <= current (next stop at or below)
            Integer next = pendingStops.floor(current);
            if (next == null) {
                // No stops below — reverse: pick lowest stop above current floor
                next = pendingStops.higher(current);
            }
            if (next != null) return OptionalInt.of(next);
        }

        // Fallback (shouldn't reach here if pendingStops is non-empty)
        return OptionalInt.of(pendingStops.first());
    }
}
