package org.example.elevator.model;

public final class HallCall {

    private final int floor;
    private final Direction direction;
    private final long timestampMs;

    public HallCall(int floor, Direction direction, long timestampMs) {
        this.floor = floor;
        this.direction = direction;
        this.timestampMs = timestampMs;
    }

    public int getFloor() { return floor; }
    public Direction getDirection() { return direction; }
    public long getTimestampMs() { return timestampMs; }

    @Override
    public String toString() {
        return "HallCall{floor=" + floor + ", direction=" + direction + "}";
    }
}
