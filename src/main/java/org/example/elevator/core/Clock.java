package org.example.elevator.core;

/**
 * Abstraction over time — enables injectable, testable time.
 *
 * <p>Without this interface, the code would call {@code System.currentTimeMillis()}
 * and {@code Thread.sleep()} directly, making it impossible to:
 * <ul>
 *   <li>Unit-test the elevator run loop without waiting for real wall-clock delays</li>
 *   <li>Control timestamps in event assertions</li>
 *   <li>Run deterministic, fast tests for time-dependent behavior (door dwell, floor travel)</li>
 * </ul>
 *
 * <p>Production code uses {@link SystemClock} (real time). Tests inject a MockClock
 * that returns instantly or advances time manually.
 */
public interface Clock {

    long currentTimeMillis();

    void sleep(long millis) throws InterruptedException;
}
