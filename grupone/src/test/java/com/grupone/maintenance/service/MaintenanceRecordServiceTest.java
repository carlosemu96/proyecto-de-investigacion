package com.grupone.maintenance.service;

import com.grupone.maintenance.model.MaintenanceRecord;
import com.grupone.maintenance.model.MaintenanceType;
import com.grupone.maintenance.model.MovementType;
import com.grupone.maintenance.model.SparePart;
import com.grupone.maintenance.model.UsedPart;
import com.grupone.maintenance.model.Vehicle;
import com.grupone.maintenance.repository.MaintenanceRecordRepository;
import com.grupone.maintenance.repository.VehicleRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.time.Clock;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** PU-04: al cerrar la orden se descuentan los repuestos y se recalculan las predicciones. */
class MaintenanceRecordServiceTest {

    private static final LocalDate TODAY = LocalDate.of(2026, 6, 30);

    private final MaintenanceRecordRepository recordRepository = mock(MaintenanceRecordRepository.class);
    private final VehicleRepository vehicleRepository = mock(VehicleRepository.class);
    private final SparePartService sparePartService = mock(SparePartService.class);
    private final VehicleService vehicleService = mock(VehicleService.class);
    private final PredictiveJobs jobs = mock(PredictiveJobs.class);
    private final StockMovementService movements = mock(StockMovementService.class);
    private final MaintenanceRecordService service = new MaintenanceRecordService(recordRepository, vehicleRepository,
            sparePartService, vehicleService, jobs, movements,
            Clock.fixed(TODAY.atStartOfDay(ZoneId.systemDefault()).toInstant(), ZoneId.systemDefault()));

    private final SparePart filter = part("p1", "Filtro de aceite", 10, 8.5);

    @BeforeEach
    void setUp() {
        when(vehicleRepository.findById("v1")).thenReturn(Optional.of(new Vehicle()));
        when(sparePartService.findById("p1")).thenReturn(filter);
        when(recordRepository.save(any(MaintenanceRecord.class))).thenAnswer(inv -> {
            MaintenanceRecord r = inv.getArgument(0);
            if (r.getId() == null) {
                r.setId("rec-000123");
            }
            return r;
        });
    }

    @Test
    void completingAnOrderDeductsPartsAndComputesCost() {
        MaintenanceRecord saved = service.create(order("COMPLETED", 2), "mecanico");

        ArgumentCaptor<StockMovementService.Movement> movement = ArgumentCaptor.forClass(StockMovementService.Movement.class);
        verify(movements).registerAutomatic(eq(filter), movement.capture());
        assertThat(movement.getValue().type()).isEqualTo(MovementType.ORDER_CONSUMPTION);
        assertThat(movement.getValue().quantity()).isEqualTo(2);
        assertThat(movement.getValue().maintenanceRecordId()).isEqualTo("rec-000123");
        assertThat(movement.getValue().reference()).isEqualTo("OT-000123");
        assertThat(saved.getInventoryApplied()).isTrue();
        assertThat(saved.getCompletedDate()).isEqualTo(TODAY);
        assertThat(saved.getTotalCost()).isEqualTo(17.0);
        verify(vehicleService).registerServiceMileage("v1", TODAY, 15_000L, "mecanico");
        verify(jobs).runForVehicle("v1");
    }

    @Test
    void plannedOrdersDoNotTouchTheInventory() {
        MaintenanceRecord saved = service.create(order("PLANNED", 2), null);

        verify(movements, never()).registerAutomatic(any(), any());
        assertThat(saved.getInventoryApplied()).isFalse();
    }

    @Test
    void insufficientStockRejectsTheOrderWithoutPartialDeductions() {
        assertThatThrownBy(() -> service.create(order("COMPLETED", 50), null))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("Stock insuficiente");
        verify(movements, never()).registerAutomatic(any(), any());
        verify(recordRepository, never()).save(any());
    }

    @Test
    void deletingACompletedOrderReturnsThePartsToTheKardex() {
        MaintenanceRecord existing = order("COMPLETED", 3);
        existing.setId("rec-000999");
        existing.setInventoryApplied(true);
        when(recordRepository.findById("rec-000999")).thenReturn(Optional.of(existing));

        service.delete("rec-000999", "admin");

        ArgumentCaptor<StockMovementService.Movement> movement = ArgumentCaptor.forClass(StockMovementService.Movement.class);
        verify(movements).registerAutomatic(eq(filter), movement.capture());
        assertThat(movement.getValue().type()).isEqualTo(MovementType.ORDER_RETURN);
        assertThat(movement.getValue().quantity()).isEqualTo(3);
    }

    @Test
    void cancellingACompletedOrderReturnsThePartsOnce() {
        MaintenanceRecord existing = order("COMPLETED", 2);
        existing.setId("rec-000777");
        existing.setInventoryApplied(true);
        existing.setParts(List.of(new UsedPart("p1", 2)));
        when(recordRepository.findById("rec-000777")).thenReturn(Optional.of(existing));

        MaintenanceRecord saved = service.update("rec-000777", order("CANCELLED", 2), "admin");

        assertThat(saved.getInventoryApplied()).isFalse();
        ArgumentCaptor<StockMovementService.Movement> movement = ArgumentCaptor.forClass(StockMovementService.Movement.class);
        verify(movements).registerAutomatic(eq(filter), movement.capture());
        assertThat(movement.getValue().type()).isEqualTo(MovementType.ORDER_RETURN);
    }

    private static MaintenanceRecord order(String status, int quantity) {
        MaintenanceRecord r = new MaintenanceRecord();
        r.setVehicleId("v1");
        r.setType(MaintenanceType.PREVENTIVE);
        r.setPlannedDate(TODAY);
        r.setMileageAtService(15_000L);
        r.setStatus(status);
        r.setComponents(List.of(" Cambio de aceite y filtros ", "Cambio de aceite y filtros"));
        r.setParts(List.of(new UsedPart("p1", quantity)));
        return r;
    }

    private static SparePart part(String id, String name, int stock, double cost) {
        SparePart p = new SparePart();
        p.setId(id);
        p.setSku("FLT-001");
        p.setName(name);
        p.setCategory("FILTERS");
        p.setStock(stock);
        p.setMinStock(2);
        p.setUnitCost(cost);
        return p;
    }
}
