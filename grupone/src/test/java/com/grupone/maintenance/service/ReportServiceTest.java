package com.grupone.maintenance.service;

import com.grupone.maintenance.model.MaintenanceRecord;
import com.grupone.maintenance.model.MaintenanceType;
import com.grupone.maintenance.model.SparePart;
import com.grupone.maintenance.model.UsedPart;
import com.grupone.maintenance.model.Vehicle;
import com.grupone.maintenance.repository.MaintenanceRecordRepository;
import com.grupone.maintenance.repository.SparePartRepository;
import com.grupone.maintenance.repository.VehicleRepository;
import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/** Reporte de un solo repuesto y filtro por categoria. */
class ReportServiceTest {

    private final MaintenanceRecordRepository recordRepository = mock(MaintenanceRecordRepository.class);
    private final VehicleRepository vehicleRepository = mock(VehicleRepository.class);
    private final SparePartRepository sparePartRepository = mock(SparePartRepository.class);
    private final ReportService service = new ReportService(recordRepository, vehicleRepository, sparePartRepository,
            mock(KpiService.class), mock(StockMovementService.class), mock(ModelEvaluationService.class),
            mock(InventoryPlanningService.class), mock(PartConsumptionService.class),
            Clock.systemDefaultZone());

    @Test
    void partDetailReportListsOnlyOrdersThatUsedThePart() {
        when(sparePartRepository.findById("p1")).thenReturn(Optional.of(part("p1", "FLT-001", "Filtro de aceite", "FILTERS")));
        when(vehicleRepository.findAll()).thenReturn(List.of(vehicle()));
        when(recordRepository.findAll()).thenReturn(List.of(
                order(LocalDate.of(2026, 3, 1), new UsedPart("p1", 2)),
                order(LocalDate.of(2026, 4, 1), new UsedPart("p2", 1)),
                order(LocalDate.of(2026, 5, 1), new UsedPart("p1", 1))));

        ReportService.ReportData data = service.partDetailReport(null, null, null, "p1");

        assertThat(data.title()).isEqualTo("Reporte de Repuesto: Filtro de aceite");
        assertThat(data.rows()).hasSize(2);
        assertThat(data.rows()).extracting(row -> row.get(6)).containsExactly("2", "1");
        assertThat(data.summary().get(1)).contains("Unidades consumidas: 3").contains("Órdenes: 2");
    }

    @Test
    void partsReportCanBeFilteredByCategoryUsingSpanishLabel() {
        when(sparePartRepository.findAll()).thenReturn(List.of(
                part("p1", "FLT-001", "Filtro de aceite", "FILTERS"),
                part("p2", "BRK-001", "Pastillas", "BRAKES")));
        when(recordRepository.findAll()).thenReturn(List.of(
                order(LocalDate.of(2026, 3, 1), new UsedPart("p1", 2)),
                order(LocalDate.of(2026, 3, 2), new UsedPart("p2", 4))));

        ReportService.ReportData data = service.partsReport(null, null, null, "Frenos");

        assertThat(data.rows()).hasSize(1);
        assertThat(data.rows().get(0).get(0)).isEqualTo("BRK-001");
        assertThat(data.summary().get(0)).isEqualTo("Categoría: Frenos");
    }

    private static SparePart part(String id, String sku, String name, String category) {
        SparePart p = new SparePart();
        p.setId(id);
        p.setSku(sku);
        p.setName(name);
        p.setCategory(category);
        p.setBrand("Bosch");
        p.setStock(5);
        p.setMinStock(2);
        p.setUnitCost(10.0);
        return p;
    }

    private static Vehicle vehicle() {
        Vehicle v = new Vehicle();
        v.setId("v1");
        v.setPlate("AB123CD");
        v.setBrand("Toyota");
        v.setModel("Hilux");
        return v;
    }

    private static MaintenanceRecord order(LocalDate date, UsedPart used) {
        MaintenanceRecord r = new MaintenanceRecord();
        r.setVehicleId("v1");
        r.setType(MaintenanceType.PREVENTIVE);
        r.setPlannedDate(date);
        r.setCompletedDate(date);
        r.setStatus("COMPLETED");
        r.setParts(List.of(used));
        return r;
    }
}
