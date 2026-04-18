package org.example.elevator.core;

import org.example.elevator.event.ElevatorEvent;
import org.example.elevator.event.EventBus;
import org.example.elevator.model.DoorState;
import org.example.elevator.model.ElevatorConfig;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.locks.ReentrantLock;

/**
 * Manages the door state machine for a single elevator.
 *
 * <h3>State machine</h3>
 * <pre>
 * CLOSED ──[open()]──► OPENING ──[timer]──► OPEN ──[dwell]──► CLOSING ──[timer]──► CLOSED
 *                                                                 │
 *                                                    [obstruction detected]
 *                                                                 │
 *                                                                 ▼
 *                                                             OPENING  (re-enter cycle)
 * </pre>
 *
 * <h3>Obstruction handling</h3>
 * If an obstruction is detected during CLOSING, the door re-opens, dwells again,
 * then retries closing. After {@link #MAX_OBSTRUCTION_RETRIES} attempts, the door
 * is force-closed (safety override, matches real elevator behavior).
 *
 * <h3>Threading</h3>
 * The door lifecycle runs on the elevator's own thread (no extra thread).
 * The {@link ReentrantLock} guards against concurrent openAndClose() calls.
 * The {@link AtomicBoolean} for obstruction allows external threads (e.g., a
 * sensor simulator) to flag an obstruction without holding the lock.
 */
public final class DoorController {

    private static final Logger log = LoggerFactory.getLogger(DoorController.class);
    private static final int MAX_OBSTRUCTION_RETRIES = 5;

    private final String elevatorId;
    private final ElevatorConfig config;
    private final Clock clock;
    private final EventBus eventBus;
    private final ReentrantLock lock = new ReentrantLock();

    // AtomicBoolean allows obstruction to be flagged from any thread
    // (e.g., a sensor thread) without acquiring the door lock
    private final AtomicBoolean obstructed = new AtomicBoolean(false);

    // volatile: read by external threads via getState(), written by elevator thread
    private volatile DoorState state = DoorState.CLOSED;
    private volatile int currentFloor;

    public DoorController(String elevatorId, ElevatorConfig config, Clock clock, EventBus eventBus) {
        this.elevatorId = elevatorId;
        this.config = config;
        this.clock = clock;
        this.eventBus = eventBus;
    }

    public DoorState getState() {
        return state;
    }

    public void setCurrentFloor(int floor) {
        this.currentFloor = floor;
    }

    /**
     * Runs the full door cycle: CLOSED → OPENING → OPEN → (dwell) → CLOSING → CLOSED.
     * Blocks until the cycle completes. Called by the elevator thread when
     * it stops at a floor — the elevator doesn't move while doors are open.
     */
    public void openAndClose() throws InterruptedException {
        lock.lock();
        try {
            open();
            dwell();
            closeWithRetry();
        } finally {
            lock.unlock();
        }
    }

    /** Can be called from any thread (e.g., door sensor). */
    public void obstructionDetected() {
        obstructed.set(true);
    }

    public void obstructionCleared() {
        obstructed.set(false);
    }

    /** Transitions: CLOSED → OPENING → (sleep doorTransitionTimeMs) → OPEN */
    private void open() throws InterruptedException {
        transition(DoorState.OPENING);
        clock.sleep(config.doorTransitionTimeMs()); // simulate door physically opening
        transition(DoorState.OPEN);
    }

    /** Simulates the configurable dwell time (doors held open for passengers). */
    private void dwell() throws InterruptedException {
        clock.sleep(config.dwellTimeMs());
    }

    /**
     * Attempts to close the door, retrying if obstructed.
     *
     * <p>Algorithm:
     * <ol>
     *   <li>If not obstructed, begin closing (OPEN → CLOSING)</li>
     *   <li>Sleep for doorTransitionTimeMs (door physically closing)</li>
     *   <li>Re-check obstruction flag — if obstructed mid-close, re-open and retry</li>
     *   <li>If clean close, transition to CLOSED and return</li>
     *   <li>After MAX_OBSTRUCTION_RETRIES, force-close regardless of obstruction</li>
     * </ol>
     */
    private void closeWithRetry() throws InterruptedException {
        for (int attempt = 0; attempt < MAX_OBSTRUCTION_RETRIES; attempt++) {
            if (!obstructed.get()) {
                transition(DoorState.CLOSING);
                clock.sleep(config.doorTransitionTimeMs());

                // Check if obstruction was flagged while door was physically closing
                if (obstructed.get()) {
                    log.info("[{}] Door obstruction detected during closing, re-opening", elevatorId);
                    open();  // re-open
                    dwell(); // dwell again to let passenger clear
                    continue;
                }

                transition(DoorState.CLOSED);
                return;
            }
            // Obstruction is active before we even start closing — wait it out
            log.info("[{}] Door obstructed, waiting before retry", elevatorId);
            open();
            dwell();
        }
        // Safety override: force close after too many retries (matches real elevator behavior)
        log.warn("[{}] Max obstruction retries reached, forcing door closed", elevatorId);
        transition(DoorState.CLOSING);
        clock.sleep(config.doorTransitionTimeMs());
        transition(DoorState.CLOSED);
        obstructed.set(false);
    }

    /** Transitions door state and publishes a DoorEvent for observability. */
    private void transition(DoorState to) {
        DoorState from = this.state;
        this.state = to;
        log.debug("[{}] Door: {} -> {} at floor {}", elevatorId, from, to, currentFloor);
        eventBus.publish(new ElevatorEvent.DoorEvent(elevatorId, from, to, currentFloor, clock.currentTimeMillis()));
    }
}
