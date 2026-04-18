package org.example.elevator.model;

/**
 * Immutable configuration for a single elevator.
 *
 * <p>Constructed via the Builder pattern — all fields have sensible defaults,
 * so callers only override what they need. Once built, the config is fully
 * immutable and safe to share across threads without synchronization.
 *
 * <p>Usage:
 * <pre>
 * ElevatorConfig config = ElevatorConfig.builder()
 *         .totalFloors(20)
 *         .maxPassengers(12)
 *         .dwellTimeMs(3000)
 *         .build();
 * </pre>
 */
public final class ElevatorConfig {

    /** Total number of floors in the building (floors are numbered 1..totalFloors). */
    private final int totalFloors;

    /**
     * Maximum number of passengers allowed in the elevator at once.
     * When at capacity, new cabin calls are rejected and the Dispatcher
     * won't assign new hall calls to this elevator.
     */
    private final int maxPassengers;

    /**
     * Maximum weight capacity in kilograms.
     * Reserved for future weight-based capacity enforcement (currently
     * passenger count is used as the primary capacity check).
     */
    private final double maxWeight;

    /**
     * How long the doors stay open (in milliseconds) before automatically closing.
     * This is the "dwell time" — the window for passengers to board/alight.
     * Typical real-world value: 2000-5000ms.
     */
    private final long dwellTimeMs;

    /**
     * Time to travel between two adjacent floors (in milliseconds).
     * Used by the Elevator run loop to simulate floor-by-floor movement.
     * Typical real-world value: 800-2000ms depending on building height.
     */
    private final long floorTravelTimeMs;

    /**
     * Time for the door to physically open or close (in milliseconds).
     * This is the transition time for CLOSED→OPENING→OPEN or OPEN→CLOSING→CLOSED.
     * Typical real-world value: 300-1000ms.
     */
    private final long doorTransitionTimeMs;

    private ElevatorConfig(Builder builder) {
        this.totalFloors = builder.totalFloors;
        this.maxPassengers = builder.maxPassengers;
        this.maxWeight = builder.maxWeight;
        this.dwellTimeMs = builder.dwellTimeMs;
        this.floorTravelTimeMs = builder.floorTravelTimeMs;
        this.doorTransitionTimeMs = builder.doorTransitionTimeMs;
    }

    public int totalFloors() { return totalFloors; }
    public int maxPassengers() { return maxPassengers; }
    public double maxWeight() { return maxWeight; }
    public long dwellTimeMs() { return dwellTimeMs; }
    public long floorTravelTimeMs() { return floorTravelTimeMs; }
    public long doorTransitionTimeMs() { return doorTransitionTimeMs; }

    public static Builder builder() { return new Builder(); }

    /**
     * Builder with sensible defaults for a typical mid-rise building elevator.
     * All values can be overridden individually.
     */
    public static final class Builder {
        private int totalFloors = 10;           // 10-floor building
        private int maxPassengers = 10;         // standard passenger elevator
        private double maxWeight = 800.0;       // ~800 kg capacity
        private long dwellTimeMs = 3000;        // 3 seconds doors open
        private long floorTravelTimeMs = 1000;  // 1 second between floors
        private long doorTransitionTimeMs = 500; // 0.5 seconds to open/close

        public Builder totalFloors(int v) { this.totalFloors = v; return this; }
        public Builder maxPassengers(int v) { this.maxPassengers = v; return this; }
        public Builder maxWeight(double v) { this.maxWeight = v; return this; }
        public Builder dwellTimeMs(long v) { this.dwellTimeMs = v; return this; }
        public Builder floorTravelTimeMs(long v) { this.floorTravelTimeMs = v; return this; }
        public Builder doorTransitionTimeMs(long v) { this.doorTransitionTimeMs = v; return this; }

        public ElevatorConfig build() { return new ElevatorConfig(this); }
    }
}
