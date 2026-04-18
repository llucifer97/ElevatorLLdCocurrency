package org.example.elevator.model;

import java.util.Collections;
import java.util.Set;
import java.util.TreeSet;

public final class ElevatorSnapshot {

    private final String elevatorId;
    private final int currentFloor;
    private final Direction direction;
    private final ElevatorState state;
    private final DoorState doorState;
    private final int passengerCount;
    private final double currentWeight;
    private final Set<Integer> pendingStops;

    public ElevatorSnapshot(String elevatorId, int currentFloor, Direction direction,
                            ElevatorState state, DoorState doorState,
                            int passengerCount, double currentWeight,
                            Set<Integer> pendingStops) {
        this.elevatorId = elevatorId;
        this.currentFloor = currentFloor;
        this.direction = direction;
        this.state = state;
        this.doorState = doorState;
        this.passengerCount = passengerCount;
        this.currentWeight = currentWeight;
        this.pendingStops = Collections.unmodifiableSet(new TreeSet<>(pendingStops));
    }

    public String getElevatorId() { return elevatorId; }
    public int getCurrentFloor() { return currentFloor; }
    public Direction getDirection() { return direction; }
    public ElevatorState getState() { return state; }
    public DoorState getDoorState() { return doorState; }
    public int getPassengerCount() { return passengerCount; }
    public double getCurrentWeight() { return currentWeight; }
    public Set<Integer> getPendingStops() { return pendingStops; }

    @Override
    public String toString() {
        return "ElevatorSnapshot{id=" + elevatorId +
                ", floor=" + currentFloor +
                ", state=" + state +
                ", dir=" + direction +
                ", stops=" + pendingStops + "}";
    }
}
