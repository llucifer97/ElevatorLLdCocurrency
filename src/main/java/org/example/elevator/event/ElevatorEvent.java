package org.example.elevator.event;

import org.example.elevator.model.*;

public interface ElevatorEvent {

    long getTimestampMs();

    final class StateChangeEvent implements ElevatorEvent {
        private final String elevatorId;
        private final ElevatorState from;
        private final ElevatorState to;
        private final long timestampMs;

        public StateChangeEvent(String elevatorId, ElevatorState from, ElevatorState to, long timestampMs) {
            this.elevatorId = elevatorId;
            this.from = from;
            this.to = to;
            this.timestampMs = timestampMs;
        }

        public String getElevatorId() { return elevatorId; }
        public ElevatorState getFrom() { return from; }
        public ElevatorState getTo() { return to; }
        @Override public long getTimestampMs() { return timestampMs; }

        @Override public String toString() {
            return "StateChange{" + elevatorId + ": " + from + " -> " + to + "}";
        }
    }

    final class DoorEvent implements ElevatorEvent {
        private final String elevatorId;
        private final DoorState from;
        private final DoorState to;
        private final int floor;
        private final long timestampMs;

        public DoorEvent(String elevatorId, DoorState from, DoorState to, int floor, long timestampMs) {
            this.elevatorId = elevatorId;
            this.from = from;
            this.to = to;
            this.floor = floor;
            this.timestampMs = timestampMs;
        }

        public String getElevatorId() { return elevatorId; }
        public DoorState getFrom() { return from; }
        public DoorState getTo() { return to; }
        public int getFloor() { return floor; }
        @Override public long getTimestampMs() { return timestampMs; }

        @Override public String toString() {
            return "DoorEvent{" + elevatorId + ": " + from + " -> " + to + " at floor " + floor + "}";
        }
    }

    final class FloorArrivalEvent implements ElevatorEvent {
        private final String elevatorId;
        private final int floor;
        private final Direction direction;
        private final long timestampMs;

        public FloorArrivalEvent(String elevatorId, int floor, Direction direction, long timestampMs) {
            this.elevatorId = elevatorId;
            this.floor = floor;
            this.direction = direction;
            this.timestampMs = timestampMs;
        }

        public String getElevatorId() { return elevatorId; }
        public int getFloor() { return floor; }
        public Direction getDirection() { return direction; }
        @Override public long getTimestampMs() { return timestampMs; }

        @Override public String toString() {
            return "FloorArrival{" + elevatorId + " at floor " + floor + " " + direction + "}";
        }
    }

    final class DispatchEvent implements ElevatorEvent {
        private final HallCall call;
        private final String assignedElevatorId;
        private final long timestampMs;

        public DispatchEvent(HallCall call, String assignedElevatorId, long timestampMs) {
            this.call = call;
            this.assignedElevatorId = assignedElevatorId;
            this.timestampMs = timestampMs;
        }

        public HallCall getCall() { return call; }
        public String getAssignedElevatorId() { return assignedElevatorId; }
        @Override public long getTimestampMs() { return timestampMs; }

        @Override public String toString() {
            return "Dispatch{" + assignedElevatorId + " -> " + call + "}";
        }
    }

    final class EmergencyEvent implements ElevatorEvent {
        private final String elevatorId;
        private final String reason;
        private final long timestampMs;

        public EmergencyEvent(String elevatorId, String reason, long timestampMs) {
            this.elevatorId = elevatorId;
            this.reason = reason;
            this.timestampMs = timestampMs;
        }

        public String getElevatorId() { return elevatorId; }
        public String getReason() { return reason; }
        @Override public long getTimestampMs() { return timestampMs; }

        @Override public String toString() {
            return "Emergency{" + elevatorId + ": " + reason + "}";
        }
    }

    final class CapacityEvent implements ElevatorEvent {
        private final String elevatorId;
        private final boolean overloaded;
        private final long timestampMs;

        public CapacityEvent(String elevatorId, boolean overloaded, long timestampMs) {
            this.elevatorId = elevatorId;
            this.overloaded = overloaded;
            this.timestampMs = timestampMs;
        }

        public String getElevatorId() { return elevatorId; }
        public boolean isOverloaded() { return overloaded; }
        @Override public long getTimestampMs() { return timestampMs; }

        @Override public String toString() {
            return "Capacity{" + elevatorId + " overloaded=" + overloaded + "}";
        }
    }
}
