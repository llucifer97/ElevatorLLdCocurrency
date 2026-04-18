package org.example.elevator.event;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.Consumer;

/**
 * Thread-safe publish/subscribe event bus for elevator state observability.
 *
 * <h3>Design choices</h3>
 * <ul>
 *   <li>Uses {@link CopyOnWriteArrayList} for the listener list — optimized for
 *       the read-heavy, write-rare pattern (events publish constantly; listeners
 *       are registered once at startup).</li>
 *   <li>Publishing is synchronous on the caller's thread (fire-and-forget).
 *       This keeps the model simple: no extra event-dispatch thread. Listeners
 *       must be non-blocking to avoid stalling the elevator thread.</li>
 *   <li>Listener exceptions are caught and logged — a failing listener never
 *       disrupts elevator operation or other listeners.</li>
 * </ul>
 */
public final class EventBus {

    private static final Logger log = LoggerFactory.getLogger(EventBus.class);

    private final List<Consumer<ElevatorEvent>> listeners = new CopyOnWriteArrayList<>();

    public void subscribe(Consumer<ElevatorEvent> listener) {
        listeners.add(listener);
    }

    public void unsubscribe(Consumer<ElevatorEvent> listener) {
        listeners.remove(listener);
    }

    /**
     * Publishes an event to all registered listeners.
     * Runs on the caller's thread — listeners must not block.
     */
    public void publish(ElevatorEvent event) {
        for (Consumer<ElevatorEvent> listener : listeners) {
            try {
                listener.accept(event);
            } catch (Exception e) {
                log.error("Event listener failed for event {}", event, e);
            }
        }
    }
}
