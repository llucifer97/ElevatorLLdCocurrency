package org.example;

import org.example.elevator.ElevatorSystem;
import org.example.elevator.event.ElevatorEvent;
import org.example.elevator.model.Direction;
import org.example.elevator.model.ElevatorConfig;
import org.example.elevator.model.ElevatorSnapshot;
import org.example.elevator.strategy.dispatch.NearestCarDispatchStrategy;
import org.example.elevator.strategy.elevator.LookSchedulingStrategy;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.function.Consumer;

public class Main {

    private static final Logger log = LoggerFactory.getLogger(Main.class);

    public static void main(String[] args) throws InterruptedException {
        ElevatorConfig config = ElevatorConfig.builder()
                .totalFloors(10)
                .maxPassengers(8)
                .dwellTimeMs(2000)
                .floorTravelTimeMs(800)
                .doorTransitionTimeMs(400)
                .build();

        ElevatorSystem system = new ElevatorSystem(
                3, config,
                new LookSchedulingStrategy(),
                new NearestCarDispatchStrategy());

        try {
            system.addListener(event -> logEvent(event));
            system.start();

            log.info("=== Scenario: Hall calls from multiple floors ===");

            system.requestElevator(5, Direction.UP);
            Thread.sleep(500);

            system.requestElevator(1, Direction.UP);
            Thread.sleep(500);

            system.requestElevator(8, Direction.DOWN);
            Thread.sleep(1000);

            log.info("=== Scenario: Cabin calls ===");
            system.requestFloor("E-1", 7);
            system.requestFloor("E-2", 3);
            Thread.sleep(1000);

            log.info("=== Scenario: Emergency stop on E-3 ===");
            system.emergencyStop("E-3");
            Thread.sleep(500);

            system.requestElevator(9, Direction.DOWN);
            Thread.sleep(500);

            log.info("=== Elevator statuses ===");
            for (ElevatorSnapshot s : system.getAllElevatorStatuses()) {
                log.info("  {} | floor={} | state={} | dir={} | stops={}",
                        s.getElevatorId(), s.getCurrentFloor(), s.getState(),
                        s.getDirection(), s.getPendingStops());
            }

            log.info("Letting simulation run for 15 seconds...");
            Thread.sleep(15_000);

            log.info("=== Final statuses ===");
            for (ElevatorSnapshot s : system.getAllElevatorStatuses()) {
                log.info("  {} | floor={} | state={} | dir={} | stops={}",
                        s.getElevatorId(), s.getCurrentFloor(), s.getState(),
                        s.getDirection(), s.getPendingStops());
            }
        } finally {
            system.close();
        }
    }

    private static void logEvent(ElevatorEvent event) {
        if (event instanceof ElevatorEvent.StateChangeEvent) {
            ElevatorEvent.StateChangeEvent e = (ElevatorEvent.StateChangeEvent) event;
            log.info("[EVENT] {} state: {} -> {}", e.getElevatorId(), e.getFrom(), e.getTo());
        } else if (event instanceof ElevatorEvent.DoorEvent) {
            ElevatorEvent.DoorEvent e = (ElevatorEvent.DoorEvent) event;
            log.info("[EVENT] {} door: {} -> {} at floor {}", e.getElevatorId(), e.getFrom(), e.getTo(), e.getFloor());
        } else if (event instanceof ElevatorEvent.FloorArrivalEvent) {
            ElevatorEvent.FloorArrivalEvent e = (ElevatorEvent.FloorArrivalEvent) event;
            log.info("[EVENT] {} arrived at floor {} ({})", e.getElevatorId(), e.getFloor(), e.getDirection());
        } else if (event instanceof ElevatorEvent.DispatchEvent) {
            ElevatorEvent.DispatchEvent e = (ElevatorEvent.DispatchEvent) event;
            log.info("[EVENT] Dispatched {} to floor {} ({})",
                    e.getAssignedElevatorId(), e.getCall().getFloor(), e.getCall().getDirection());
        } else if (event instanceof ElevatorEvent.EmergencyEvent) {
            ElevatorEvent.EmergencyEvent e = (ElevatorEvent.EmergencyEvent) event;
            log.warn("[EVENT] {} EMERGENCY: {}", e.getElevatorId(), e.getReason());
        } else if (event instanceof ElevatorEvent.CapacityEvent) {
            ElevatorEvent.CapacityEvent e = (ElevatorEvent.CapacityEvent) event;
            log.warn("[EVENT] {} capacity overloaded={}", e.getElevatorId(), e.isOverloaded());
        }
    }
}
