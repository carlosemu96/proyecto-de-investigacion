package com.grupone.maintenance.service;

import com.grupone.maintenance.dto.ConsumptionAnalysis;
import com.grupone.maintenance.model.MaintenanceRecord;
import com.grupone.maintenance.model.MaintenanceType;
import com.grupone.maintenance.model.MovementType;
import com.grupone.maintenance.model.SparePart;
import com.grupone.maintenance.model.StockMovement;
import com.grupone.maintenance.model.UsedPart;
import com.grupone.maintenance.model.Vehicle;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/** Vehiculos recurrentes, entradas/salidas, rotacion y ABC. */
class PartConsumptionServiceTest {

    private static final LocalDate FROM = LocalDate.of(2026, 1, 1);
    private static final LocalDate TO = LocalDate.of(2026, 6, 30);

    @Test
    void ranksVehiclesByOrdersAndAttributesConsumptionToRecurrentOnes() {
        List<Vehicle> vehicles = List.of(vehicle("v1", "AAA"), vehicle("v2", "BBB"), vehicle("v3", "CCC"));
        List<SparePart> parts = List.of(part("filter", 10.0), part("pads", 50.0));
        List<MaintenanceRecord> records = new ArrayList<>();
        for (int i = 0; i < 5; i++) {
            records.add(order("v1", FROM.plusDays(10 + i * 20), "filter", 1));
        }
        records.add(order("v2", FROM.plusDays(30), "filter", 1));
        records.add(order("v2", FROM.plusDays(60), "pads", 1));
        records.add(order("v3", FROM.plusDays(90), "pads", 2));
        MaintenanceRecord cancelled = order("v3", FROM.plusDays(95), "pads", 4);
        cancelled.setStatus("CANCELLED");
        records.add(cancelled);

        ConsumptionAnalysis a = PartConsumptionService.analyze(FROM, TO, 1, vehicles, records, parts, List.of(), Map.of());

        assertThat(a.totalOrders()).isEqualTo(8);
        assertThat(a.vehicles().get(0).plate()).isEqualTo("AAA");
        assertThat(a.vehicles().get(0).recurrent()).isTrue();
        assertThat(a.vehicles().get(1).recurrent()).isFalse();
        ConsumptionAnalysis.PartConsumption filter = a.parts().get(0);
        assertThat(filter.sparePartId()).isEqualTo("filter");
        assertThat(filter.consumedInOrders()).isEqualTo(6);
        assertThat(filter.consumedByRecurrent()).isEqualTo(5);
        assertThat(filter.recurrentShare()).isEqualTo(83.33);
        assertThat(filter.topVehicles()).first().isEqualTo("AAA (5)");
    }

    @Test
    void entriesExitsRotationAndAbc() {
        List<SparePart> parts = List.of(part("expensive", 100.0), part("cheap", 1.0));
        List<StockMovement> movements = List.of(
                movement("expensive", FROM.minusDays(5), MovementType.INITIAL, 10, 1000, 10),
                movement("expensive", FROM.plusDays(10), MovementType.PURCHASE, 10, 1000, 20),
                movement("expensive", FROM.plusDays(20), MovementType.ORDER_CONSUMPTION, 16, 1600, 4),
                movement("cheap", FROM.plusDays(1), MovementType.INITIAL, 50, 50, 50),
                movement("cheap", FROM.plusDays(30), MovementType.ORDER_CONSUMPTION, 10, 10, 40));

        ConsumptionAnalysis a = PartConsumptionService.analyze(FROM, TO, 10, List.of(), List.of(), parts, movements, Map.of());

        ConsumptionAnalysis.PartConsumption expensive = a.parts().stream()
                .filter(p -> p.sparePartId().equals("expensive")).findFirst().orElseThrow();
        assertThat(expensive.entries()).isEqualTo(10);
        assertThat(expensive.exits()).isEqualTo(16);
        assertThat(expensive.averageStock()).isEqualTo(7.0); // (10 + 4) / 2
        assertThat(expensive.rotation()).isEqualTo(2.29);
        assertThat(expensive.abcClass()).isEqualTo("A");
        ConsumptionAnalysis.PartConsumption cheap = a.parts().stream()
                .filter(p -> p.sparePartId().equals("cheap")).findFirst().orElseThrow();
        assertThat(cheap.abcClass()).isEqualTo("C");
        assertThat(a.abc().get(0).valueShare()).isGreaterThan(99.0);
    }

    private static Vehicle vehicle(String id, String plate) {
        Vehicle v = new Vehicle();
        v.setId(id);
        v.setPlate(plate);
        v.setBrand("Toyota");
        v.setModel("Hilux");
        return v;
    }

    private static SparePart part(String id, double cost) {
        SparePart p = new SparePart();
        p.setId(id);
        p.setSku(id.toUpperCase());
        p.setName(id);
        p.setStock(5);
        p.setUnitCost(cost);
        return p;
    }

    private static MaintenanceRecord order(String vehicleId, LocalDate date, String partId, int qty) {
        MaintenanceRecord r = new MaintenanceRecord();
        r.setVehicleId(vehicleId);
        r.setType(MaintenanceType.PREVENTIVE);
        r.setStatus("COMPLETED");
        r.setPlannedDate(date);
        r.setCompletedDate(date);
        r.setParts(List.of(new UsedPart(partId, qty)));
        return r;
    }

    private static int seq = 0;

    private static StockMovement movement(String partId, LocalDate date, MovementType type, int qty, double total,
                                          int balance) {
        StockMovement m = new StockMovement();
        m.setSparePartId(partId);
        m.setDate(date);
        m.setCreatedAt(Instant.ofEpochSecond(1_000_000L + seq++));
        m.setType(type);
        m.setQuantity(qty);
        m.setTotalCost(total);
        m.setBalanceQuantity(balance);
        return m;
    }
}
