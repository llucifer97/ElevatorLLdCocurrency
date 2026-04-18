package org.example.elevator.core;

import org.example.elevator.event.ElevatorEvent;
import org.example.elevator.event.EventBus;
import org.example.elevator.model.*;
import org.example.elevator.strategy.elevator.ElevatorSchedulingStrategy;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.OptionalInt;
import java.util.Set;
import java.util.TreeSet;
import java.util.Collections;
import java.util.concurrent.ConcurrentSkipListSet;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.locks.Condition;
import java.util.concurrent.locks.ReentrantLock;

/**
 * Represents a single elevator car with its own dedicated thread.
 *
 * <h3>Threading model</h3>
 * Each Elevator runs on its own thread via {@link #run()}. The thread parks
 * (zero CPU) on a {@link Condition} when idle, and wakes instantly when a new
 * hall/cabin call arrives. This 1-thread-per-elevator design naturally maps to
 * the sequential lifecycle (move → stop → open door → dwell → close door) and
 * provides fault isolation — an uncaught exception in one elevator's thread
 * only takes that elevator out of service.
 *
 * <h3>Synchronization</h3>
 * <ul>
 *   <li>{@code pendingStops}: {@link ConcurrentSkipListSet} — lock-free reads,
 *       concurrent adds. Also a {@link java.util.NavigableSet}, required by the
 *       LOOK strategy for directional floor lookups (ceiling/floor).</li>
 *   <li>{@code state}, {@code currentFloor}, {@code direction}: volatile fields.
 *       Only the elevator's own thread mutates them, but caller threads read them
 *       via {@link #snapshot()}.</li>
 *   <li>{@code runLock} + {@code newRequest}: used solely to park/wake the run loop.
 *       External calls ({@link #addHallCall}, {@link #addCabinCall}) acquire the
 *       lock only briefly to signal the Condition.</li>
 * </ul>
 *
 * <h3>State machine</h3>
 * <pre>
 * IDLE ──[call assigned]──► MOVING_UP / MOVING_DOWN
 * MOVING_UP/DOWN ──[arrived at stop]──► STOPPED
 * STOPPED ──[door cycle done, more stops]──► MOVING_UP / MOVING_DOWN
 * STOPPED ──[door cycle done, no stops]──► IDLE
 * ANY ──[emergencyStop()]──► OUT_OF_SERVICE
 * ANY ──[setMaintenance(true)]──► MAINTENANCE
 * MAINTENANCE ──[setMaintenance(false)]──► IDLE
 * OUT_OF_SERVICE ──[resetFromOutOfService()]──► IDLE
 * </pre>
 */
public final class Elevator implements Runnable {

    private static final Logger log = LoggerFactory.getLogger(Elevator.class);

    private final String id;
    private final ElevatorConfig config;
    private final Clock clock;
    private final EventBus eventBus;
    private final DoorController doorController;
    private final ElevatorSchedulingStrategy schedulingStrategy;

    // volatile: written only by the elevator thread, read by caller threads via snapshot()
    private volatile ElevatorState state = ElevatorState.IDLE;
    private volatile int currentFloor = 1;
    private volatile Direction direction = Direction.NONE;

    // AtomicInteger: updated by external boarding/alighting calls from any thread
    private final AtomicInteger passengerCount = new AtomicInteger(0);

    // ConcurrentSkipListSet chosen over synchronized TreeSet because:
    // 1) It's a NavigableSet — needed by LOOK strategy for ceiling()/floor() lookups
    // 2) Lock-free reads — the elevator thread reads it on every floor arrival
    // 3) Concurrent adds — caller threads add stops without blocking the elevator thread
    private final ConcurrentSkipListSet<Integer> pendingStops = new ConcurrentSkipListSet<>();

    // Lock + Condition for parking the elevator thread when idle.
    // The thread awaits newRequest when pendingStops is empty, and wakes
    // when addHallCall/addCabinCall signals it.
    private final ReentrantLock runLock = new ReentrantLock();
    private final Condition newRequest = runLock.newCondition();

    public Elevator(String id, ElevatorConfig config, Clock clock,
                    EventBus eventBus, ElevatorSchedulingStrategy schedulingStrategy) {
        this.id = id;
        this.config = config;
        this.clock = clock;
        this.eventBus = eventBus;
        this.schedulingStrategy = schedulingStrategy;
        this.doorController = new DoorController(id, config, clock, eventBus);
        this.doorController.setCurrentFloor(currentFloor);
    }

    public String getId() { return id; }
    public ElevatorState getState() { return state; }
    public int getCurrentFloor() { return currentFloor; }
    public Direction getDirection() { return direction; }
    public int getPassengerCount() { return passengerCount.get(); }
    public DoorState getDoorState() { return doorController.getState(); }

    /**
     * Returns an immutable point-in-time snapshot of this elevator's state.
     * Used by the Dispatcher and dispatch strategies so they never touch
     * mutable internals — strategy decisions are pure functions on snapshots.
     */
    public ElevatorSnapshot snapshot() {
        return new ElevatorSnapshot(
                id, currentFloor, direction, state, doorController.getState(),
                passengerCount.get(), 0.0,
                Collections.unmodifiableSet(new TreeSet<>(pendingStops))
        );
    }

    /**
     * Adds a cabin call (button pressed inside the elevator).
     * Rejects the call if the elevator is non-operational, the floor is invalid,
     * or the elevator is at capacity.
     *
     * Thread-safe: pendingStops.add is lock-free; signal() briefly acquires
     * runLock only to wake the elevator thread.
     */
    public boolean addCabinCall(CabinCall call) {
        if (state == ElevatorState.OUT_OF_SERVICE || state == ElevatorState.MAINTENANCE) {
            log.warn("[{}] Rejecting cabin call: elevator is {}", id, state);
            return false;
        }
        if (call.getDestinationFloor() < 1 || call.getDestinationFloor() > config.totalFloors()) {
            log.warn("[{}] Rejecting cabin call: invalid floor {}", id, call.getDestinationFloor());
            return false;
        }
        if (passengerCount.get() >= config.maxPassengers()) {
            log.warn("[{}] Rejecting cabin call: at capacity", id);
            eventBus.publish(new ElevatorEvent.CapacityEvent(id, true, clock.currentTimeMillis()));
            return false;
        }

        pendingStops.add(call.getDestinationFloor());
        signal(); // wake the elevator thread if it's parked
        return true;
    }

    /**
     * Adds a hall call (assigned by the Dispatcher after bank-level routing).
     * Unlike cabin calls, hall calls don't check capacity — the elevator
     * hasn't picked up the passenger yet.
     */
    public void addHallCall(HallCall call) {
        if (state == ElevatorState.OUT_OF_SERVICE || state == ElevatorState.MAINTENANCE) {
            log.warn("[{}] Rejecting hall call: elevator is {}", id, state);
            return;
        }
        pendingStops.add(call.getFloor());
        signal();
    }

    /**
     * Emergency stop: immediately transitions to OUT_OF_SERVICE,
     * clears all pending stops. Takes priority over any in-progress movement
     * because the run loop checks isOperational() on every floor arrival.
     */
    public void emergencyStop() {
        log.warn("[{}] EMERGENCY STOP", id);
        transitionState(ElevatorState.OUT_OF_SERVICE);
        pendingStops.clear();
        eventBus.publish(new ElevatorEvent.EmergencyEvent(id, "Emergency stop activated", clock.currentTimeMillis()));
        signal(); // wake thread so it exits the await loop and sees the new state
    }

    /**
     * Toggles maintenance mode. When entering maintenance, all pending stops
     * are cleared (no new passengers should be served). When exiting, the
     * elevator returns to IDLE and is eligible for dispatch again.
     */
    public void setMaintenance(boolean on) {
        if (on) {
            log.info("[{}] Entering maintenance mode", id);
            transitionState(ElevatorState.MAINTENANCE);
            pendingStops.clear();
        } else {
            log.info("[{}] Exiting maintenance mode", id);
            transitionState(ElevatorState.IDLE);
            direction = Direction.NONE;
        }
        signal();
    }

    public void resetFromOutOfService() {
        if (state == ElevatorState.OUT_OF_SERVICE) {
            transitionState(ElevatorState.IDLE);
            direction = Direction.NONE;
        }
    }

    public void boardPassengers(int count) {
        int current = passengerCount.addAndGet(count);
        if (current >= config.maxPassengers()) {
            eventBus.publish(new ElevatorEvent.CapacityEvent(id, true, clock.currentTimeMillis()));
        }
    }

    public void alightPassengers(int count) {
        passengerCount.addAndGet(-count);
    }

    public DoorController getDoorController() {
        return doorController;
    }

    /**
     * Main run loop — executes on a dedicated thread per elevator.
     *
     * <p>Algorithm:
     * <ol>
     *   <li>Park (await) while there are no pending stops and elevator is operational</li>
     *   <li>If elevator went non-operational (emergency/maintenance), sleep briefly and re-check</li>
     *   <li>Ask the pluggable scheduling strategy for the next floor to visit</li>
     *   <li>Move floor-by-floor toward that target, stopping at intermediate floors
     *       if they're in pendingStops (this is how the LOOK strategy serves en-route stops)</li>
     *   <li>At each stop: remove from pendingStops, open/close doors, re-query strategy
     *       for a potentially new target</li>
     *   <li>When no more stops remain, transition to IDLE</li>
     * </ol>
     *
     * <p>Fault isolation: any uncaught exception is caught here, transitions the elevator
     * to OUT_OF_SERVICE, and publishes an EmergencyEvent. Other elevator threads are unaffected.
     */
    @Override
    public void run() {
        log.info("[{}] Elevator thread started at floor {}", id, currentFloor);
        try {
            while (!Thread.currentThread().isInterrupted()) {
                // --- PARK: wait for work ---
                // Acquire lock to safely call await() on the Condition.
                // The lock is held only during the await check, not during movement.
                runLock.lock();
                try {
                    while (pendingStops.isEmpty() && isOperational()) {
                        newRequest.await(); // releases lock, parks thread, zero CPU
                    }
                } finally {
                    runLock.unlock();
                }

                // If we woke up because of emergency/maintenance, don't process stops
                if (!isOperational()) {
                    clock.sleep(500); // avoid busy-spin; re-check after brief pause
                    continue;
                }

                // --- DECIDE: ask strategy for next stop ---
                OptionalInt nextFloor = schedulingStrategy.nextStop(snapshot(), pendingStops);
                if (!nextFloor.isPresent()) {
                    if (state != ElevatorState.IDLE) {
                        transitionState(ElevatorState.IDLE);
                        direction = Direction.NONE;
                    }
                    continue;
                }

                // --- MOVE: travel to target floor ---
                int target = nextFloor.getAsInt();
                moveToFloor(target);
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt(); // preserve interrupt status
            log.info("[{}] Elevator thread interrupted", id);
        } catch (Exception e) {
            // Fault isolation: catch-all prevents one elevator from crashing the system.
            // The elevator goes OUT_OF_SERVICE; the Dispatcher will stop assigning to it.
            log.error("[{}] Elevator thread failed", id, e);
            transitionState(ElevatorState.OUT_OF_SERVICE);
            eventBus.publish(new ElevatorEvent.EmergencyEvent(id, "Unhandled exception: " + e.getMessage(),
                    clock.currentTimeMillis()));
        }
    }

    /**
     * Moves the elevator floor-by-floor toward the target.
     *
     * <p>At each intermediate floor, checks if that floor is in pendingStops
     * (e.g., a new hall call arrived while we were moving, or the LOOK strategy
     * picks up en-route stops). If so, stops there, runs the door cycle, then
     * re-queries the strategy for a new target — the target may change direction
     * if LOOK decides to reverse.
     */
    private void moveToFloor(int target) throws InterruptedException {
        // Edge case: already at the target floor (e.g., hall call on current floor)
        if (target == currentFloor) {
            stopAtCurrentFloor();
            return;
        }

        Direction moveDir = target > currentFloor ? Direction.UP : Direction.DOWN;
        direction = moveDir;
        transitionState(moveDir == Direction.UP ? ElevatorState.MOVING_UP : ElevatorState.MOVING_DOWN);

        // Move one floor at a time, simulating travel time
        while (currentFloor != target && isOperational()) {
            clock.sleep(config.floorTravelTimeMs()); // simulate travel between floors

            currentFloor += (moveDir == Direction.UP) ? 1 : -1;
            doorController.setCurrentFloor(currentFloor);

            eventBus.publish(new ElevatorEvent.FloorArrivalEvent(
                    id, currentFloor, direction, clock.currentTimeMillis()));

            log.debug("[{}] Arrived at floor {}", id, currentFloor);

            // Check if this intermediate floor has a pending stop (en-route pickup)
            if (pendingStops.contains(currentFloor)) {
                stopAtCurrentFloor();

                // After stopping, re-query strategy — target may change
                // (e.g., new calls arrived, or LOOK reverses direction)
                if (!pendingStops.isEmpty() && currentFloor != target) {
                    OptionalInt next = schedulingStrategy.nextStop(snapshot(), pendingStops);
                    if (next.isPresent()) {
                        target = next.getAsInt();
                        moveDir = target > currentFloor ? Direction.UP : Direction.DOWN;
                        direction = moveDir;
                        transitionState(moveDir == Direction.UP ? ElevatorState.MOVING_UP : ElevatorState.MOVING_DOWN);
                    } else {
                        return; // no more stops, return to idle in caller
                    }
                }
            }
        }

        // All stops served — go idle
        if (pendingStops.isEmpty() && isOperational()) {
            transitionState(ElevatorState.IDLE);
            direction = Direction.NONE;
        }
    }

    /**
     * Stops at the current floor: removes it from pending stops, transitions
     * to STOPPED, runs the full door open/dwell/close cycle, then returns.
     */
    private void stopAtCurrentFloor() throws InterruptedException {
        pendingStops.remove(currentFloor);
        transitionState(ElevatorState.STOPPED);
        doorController.openAndClose(); // blocks until door cycle completes
        if (pendingStops.isEmpty()) {
            transitionState(ElevatorState.IDLE);
            direction = Direction.NONE;
        }
    }

    private boolean isOperational() {
        return state != ElevatorState.OUT_OF_SERVICE && state != ElevatorState.MAINTENANCE;
    }

    /**
     * Transitions the elevator state and publishes a StateChangeEvent.
     * No-op if already in the target state (prevents duplicate events).
     */
    private void transitionState(ElevatorState to) {
        ElevatorState from = this.state;
        if (from == to) return;
        this.state = to;
        log.debug("[{}] State: {} -> {}", id, from, to);
        eventBus.publish(new ElevatorEvent.StateChangeEvent(id, from, to, clock.currentTimeMillis()));
    }

    /**
     * Wakes the elevator thread if it's parked on the Condition.
     * Acquires runLock only briefly to call signalAll().
     */
    private void signal() {
        runLock.lock();
        try {
            newRequest.signalAll();
        } finally {
            runLock.unlock();
        }
    }
}
