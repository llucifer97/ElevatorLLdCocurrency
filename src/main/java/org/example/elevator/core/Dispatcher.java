package org.example.elevator.core;

import org.example.elevator.event.ElevatorEvent;
import org.example.elevator.event.EventBus;
import org.example.elevator.model.ElevatorSnapshot;
import org.example.elevator.model.ElevatorState;
import org.example.elevator.model.HallCall;
import org.example.elevator.strategy.dispatch.DispatchStrategy;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Routes hall calls to the best elevator using a pluggable {@link DispatchStrategy}.
 *
 * <h3>Why no dedicated dispatcher thread?</h3>
 * Dispatch runs synchronously on the caller's thread because it's a pure computation
 * on immutable {@link ElevatorSnapshot}s. The entire dispatch decision completes in
 * microseconds (well under the 10ms NFR for 16 elevators), so there's no benefit to
 * adding a queue + dedicated thread — that would only add latency and complexity.
 *
 * <h3>Thread safety</h3>
 * <ul>
 *   <li>{@link Elevator#snapshot()} returns an immutable copy — strategies never
 *       touch mutable elevator state</li>
 *   <li>{@link DispatchStrategy#selectElevator} is a pure function on immutable data</li>
 *   <li>{@link Elevator#addHallCall} is internally thread-safe</li>
 * </ul>
 * No global lock is needed. Multiple concurrent hall calls can be dispatched safely.
 */
public final class Dispatcher {

    private static final Logger log = LoggerFactory.getLogger(Dispatcher.class);

    private final Map<String, Elevator> elevatorMap; // O(1) lookup by ID after strategy selects
    private final List<Elevator> elevators;
    private final DispatchStrategy strategy;
    private final EventBus eventBus;
    private final Clock clock;

    public Dispatcher(List<Elevator> elevators, DispatchStrategy strategy, EventBus eventBus, Clock clock) {
        this.elevators = elevators;
        this.elevatorMap = new HashMap<>();
        for (Elevator e : elevators) {
            elevatorMap.put(e.getId(), e);
        }
        this.strategy = strategy;
        this.eventBus = eventBus;
        this.clock = clock;
    }

    /**
     * Dispatches a hall call to the best available elevator.
     *
     * <p>Steps:
     * <ol>
     *   <li>Collect immutable snapshots of all operational elevators</li>
     *   <li>Pass snapshots to the pluggable strategy to pick the best one</li>
     *   <li>Add the hall call to the selected elevator's pending stops</li>
     * </ol>
     */
    public void dispatch(HallCall call) {
        // Filter out non-operational elevators and take immutable snapshots
        List<ElevatorSnapshot> available = new ArrayList<>();
        for (Elevator e : elevators) {
            if (e.getState() != ElevatorState.OUT_OF_SERVICE
                    && e.getState() != ElevatorState.MAINTENANCE) {
                available.add(e.snapshot());
            }
        }

        if (available.isEmpty()) {
            log.warn("No available elevators for hall call at floor {} {}", call.getFloor(), call.getDirection());
            return;
        }

        // Strategy decides which elevator — pure function on immutable data
        String selectedId = strategy.selectElevator(call, available);
        Elevator target = elevatorMap.get(selectedId);

        if (target == null) {
            log.error("Dispatch strategy returned unknown elevator ID: {}", selectedId);
            return;
        }

        log.info("Dispatching elevator [{}] to floor {} ({})", selectedId, call.getFloor(), call.getDirection());
        target.addHallCall(call);
        eventBus.publish(new ElevatorEvent.DispatchEvent(call, selectedId, clock.currentTimeMillis()));
    }
}
