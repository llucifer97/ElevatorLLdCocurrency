package org.example.elevator;

import org.example.elevator.core.Clock;
import org.example.elevator.core.Dispatcher;
import org.example.elevator.core.Elevator;
import org.example.elevator.core.SystemClock;
import org.example.elevator.event.ElevatorEvent;
import org.example.elevator.event.EventBus;
import org.example.elevator.model.*;
import org.example.elevator.strategy.dispatch.DispatchStrategy;
import org.example.elevator.strategy.elevator.ElevatorSchedulingStrategy;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.ThreadFactory;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Consumer;

/**
 * Top-level facade for the elevator control system.
 *
 * <p>Bootstraps N elevators, a Dispatcher, and an EventBus. Manages the thread
 * pool lifecycle. This is the single entry point for external code — all public
 * methods are thread-safe.
 *
 * <h3>Threading model</h3>
 * <ul>
 *   <li>One dedicated thread per elevator, managed by a fixed thread pool</li>
 *   <li>Threads are daemon threads — they won't prevent JVM shutdown</li>
 *   <li>Each thread has an UncaughtExceptionHandler for fault isolation</li>
 *   <li>Hall calls and cabin calls can be submitted from any thread (caller's thread)</li>
 *   <li>Dispatch runs synchronously on the caller's thread (sub-millisecond)</li>
 * </ul>
 *
 * <h3>Pluggability</h3>
 * Both the per-elevator scheduling strategy and the bank-level dispatch strategy
 * are injected via constructor, satisfying the Open/Closed Principle.
 */
public final class ElevatorSystem implements AutoCloseable {

    private static final Logger log = LoggerFactory.getLogger(ElevatorSystem.class);

    private final List<Elevator> elevators;
    private final Map<String, Elevator> elevatorMap;
    private final Dispatcher dispatcher;
    private final EventBus eventBus;
    private final Clock clock;
    private final ExecutorService threadPool;

    /** Production constructor — uses real system clock. */
    public ElevatorSystem(int numElevators, ElevatorConfig config,
                          ElevatorSchedulingStrategy schedulingStrategy,
                          DispatchStrategy dispatchStrategy) {
        this(numElevators, config, schedulingStrategy, dispatchStrategy, new SystemClock());
    }

    /** Test constructor — accepts injectable clock for deterministic testing. */
    public ElevatorSystem(int numElevators, ElevatorConfig config,
                          ElevatorSchedulingStrategy schedulingStrategy,
                          DispatchStrategy dispatchStrategy,
                          Clock clock) {
        this.clock = clock;
        this.eventBus = new EventBus();

        List<Elevator> list = new ArrayList<>();
        for (int i = 1; i <= numElevators; i++) {
            String id = "E-" + i;
            list.add(new Elevator(id, config, clock, eventBus, schedulingStrategy));
        }
        this.elevators = Collections.unmodifiableList(list);

        this.elevatorMap = new HashMap<>();
        for (Elevator e : elevators) {
            elevatorMap.put(e.getId(), e);
        }

        this.dispatcher = new Dispatcher(elevators, dispatchStrategy, eventBus, clock);

        // Named threads for debuggability (visible in thread dumps and logs)
        final AtomicInteger threadNum = new AtomicInteger(1);
        this.threadPool = Executors.newFixedThreadPool(numElevators, new ThreadFactory() {
            @Override
            public Thread newThread(Runnable r) {
                Thread t = new Thread(r, "elevator-" + threadNum.getAndIncrement());
                t.setDaemon(true); // don't block JVM shutdown
                t.setUncaughtExceptionHandler((thread, ex) -> log.error("Uncaught exception in thread {}", thread.getName(), ex));
                return t;
            }
        });
    }

    /** Starts all elevator threads. Call once after construction. */
    public void start() {
        log.info("Starting elevator system with {} elevators", elevators.size());
        for (Elevator e : elevators) {
            threadPool.submit(e);
        }
    }

    /** Hall call — user on a floor presses UP or DOWN button. Routed via Dispatcher. */
    public void requestElevator(int floor, Direction direction) {
        HallCall call = new HallCall(floor, direction, clock.currentTimeMillis());
        dispatcher.dispatch(call);
    }

    /** Cabin call — user inside an elevator presses a destination floor button. */
    public boolean requestFloor(String elevatorId, int floor) {
        Elevator elevator = elevatorMap.get(elevatorId);
        if (elevator == null) {
            log.warn("Unknown elevator ID: {}", elevatorId);
            return false;
        }
        CabinCall call = new CabinCall(floor, clock.currentTimeMillis());
        return elevator.addCabinCall(call);
    }

    public void emergencyStop(String elevatorId) {
        Elevator elevator = elevatorMap.get(elevatorId);
        if (elevator != null) {
            elevator.emergencyStop();
        }
    }

    public void setMaintenance(String elevatorId, boolean on) {
        Elevator elevator = elevatorMap.get(elevatorId);
        if (elevator != null) {
            elevator.setMaintenance(on);
        }
    }

    public ElevatorSnapshot getElevatorStatus(String elevatorId) {
        Elevator elevator = elevatorMap.get(elevatorId);
        return elevator != null ? elevator.snapshot() : null;
    }

    public List<ElevatorSnapshot> getAllElevatorStatuses() {
        List<ElevatorSnapshot> snapshots = new ArrayList<>();
        for (Elevator e : elevators) {
            snapshots.add(e.snapshot());
        }
        return snapshots;
    }

    public void addListener(Consumer<ElevatorEvent> listener) {
        eventBus.subscribe(listener);
    }

    public void removeListener(Consumer<ElevatorEvent> listener) {
        eventBus.unsubscribe(listener);
    }

    /** Shuts down all elevator threads. Waits up to 5 seconds for graceful termination. */
    @Override
    public void close() {
        log.info("Shutting down elevator system");
        threadPool.shutdownNow(); // interrupts all elevator threads
        try {
            if (!threadPool.awaitTermination(5, TimeUnit.SECONDS)) {
                log.warn("Thread pool did not terminate in time");
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }
}
