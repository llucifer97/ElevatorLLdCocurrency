package org.example.elevator.model;

public final class CabinCall {

    private final int destinationFloor;
    private final long timestampMs;

    public CabinCall(int destinationFloor, long timestampMs) {
        this.destinationFloor = destinationFloor;
        this.timestampMs = timestampMs;
    }

    public int getDestinationFloor() { return destinationFloor; }
    public long getTimestampMs() { return timestampMs; }

    @Override
    public String toString() {
        return "CabinCall{destinationFloor=" + destinationFloor + "}";
    }
}
