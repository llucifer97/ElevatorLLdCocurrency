package org.example.elevator.strategy.dispatch;

import org.example.elevator.model.Direction;
import org.example.elevator.model.ElevatorSnapshot;
import org.example.elevator.model.ElevatorState;
import org.example.elevator.model.HallCall;

import java.util.Comparator;
import java.util.List;

/**
 * Nearest Car dispatch strategy.
 *
 * <p>Picks the elevator that is closest to the hall call floor, with a preference
 * for elevators already heading in the right direction. This avoids assigning an
 * elevator that would need to reverse.
 *
 * <h3>Scoring algorithm</h3>
 * <ul>
 *   <li>IDLE elevator: score = distance (floor difference). Best candidate since
 *       it can immediately head toward the call.</li>
 *   <li>Moving in the same direction AND on the way: score = distance. The elevator
 *       can pick up the passenger en-route without detour.</li>
 *   <li>Moving in wrong direction or away from call: score = distance + 1000 (penalty).
 *       This heavily deprioritizes elevators that would need to reverse, finish their
 *       current run, or travel past the call floor first.</li>
 * </ul>
 *
 * <p>The elevator with the lowest score is selected. Ties are broken by stream ordering
 * (effectively elevator ID order).
 */
public final class NearestCarDispatchStrategy implements DispatchStrategy {

    @Override
    public String selectElevator(HallCall call, List<ElevatorSnapshot> elevators) {
        return elevators.stream()
                .min(Comparator.comparingInt(s -> score(s, call)))
                .map(ElevatorSnapshot::getElevatorId)
                .orElseThrow(() -> new IllegalStateException("No available elevators"));
    }

    private int score(ElevatorSnapshot snapshot, HallCall call) {
        int distance = Math.abs(snapshot.getCurrentFloor() - call.getFloor());

        // Idle elevators are scored purely on distance — no penalty
        if (snapshot.getState() == ElevatorState.IDLE) {
            return distance;
        }

        // Elevator heading toward the call in the right direction — no penalty
        boolean sameDirection = isHeadingToward(snapshot, call);
        if (sameDirection) {
            return distance;
        }

        // Wrong direction or heading away — heavy penalty to deprioritize
        return distance + 1000;
    }

    /**
     * Returns true if the elevator is heading toward the call floor AND
     * moving in the same direction the passenger wants to go.
     * E.g., elevator at floor 3 moving UP can serve an UP call at floor 5,
     * but NOT a DOWN call at floor 5 (it would pass the floor going the wrong way).
     */
    private boolean isHeadingToward(ElevatorSnapshot snapshot, HallCall call) {
        Direction dir = snapshot.getDirection();
        int current = snapshot.getCurrentFloor();
        int target = call.getFloor();

        if (dir == Direction.UP && target >= current && call.getDirection() == Direction.UP) {
            return true;
        }
        if (dir == Direction.DOWN && target <= current && call.getDirection() == Direction.DOWN) {
            return true;
        }
        return false;
    }
}
