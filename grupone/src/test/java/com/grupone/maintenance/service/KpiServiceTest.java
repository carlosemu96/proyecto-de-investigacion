package com.grupone.maintenance.service;

import com.grupone.maintenance.dto.KpiResponse;
import com.grupone.maintenance.model.MaintenanceRecord;
import com.grupone.maintenance.model.MaintenanceType;
import com.grupone.maintenance.model.Vehicle;
import com.grupone.maintenance.repository.MaintenanceRecordRepository;
import com.grupone.maintenance.repository.PredictionRepository;
import com.grupone.maintenance.repository.VehicleRepository;
import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/** PU-07: MTBF, MTTR, disponibilidad y porcentaje planificado coinciden con el calculo manual. */
class KpiServiceTest {

    private static final LocalDate TODAY = LocalDate.of(2026, 6, 30);

    private final VehicleRepository vehicleRepository = mock(VehicleRepository.class);
    private final MaintenanceRecordRepository recordRepository = mock(MaintenanceRecordRepository.class);
    private final PredictionRepository predictionRepository = mock(PredictionRepository.class);
    private final KpiService service = new KpiService(vehicleRepository, recordRepository, predictionRepository,
            Clock.fixed(TODAY.atStartOfDay(ZoneId.systemDefault()).toInstant(), ZoneId.systemDefault()));

    @Test
    void computesReliabilityIndicatorsForThePeriod() {
        Vehicle v = new Vehicle();
        v.setId("v1");
        v.setPlate("AB123CD");
        v.setBrand("Toyota");
        v.setModel("Hilux");
        when(vehicleRepository.findAll()).thenReturn(List.of(v));
        when(predictionRepository.findAll()).thenReturn(List.of());
        when(recordRepository.findAll()).thenReturn(List.of(
                record(MaintenanceType.CORRECTIVE, LocalDate.of(2026, 2, 1), LocalDate.of(2026, 2, 3), 300.0),
                record(MaintenanceType.CORRECTIVE, LocalDate.of(2026, 4, 10), LocalDate.of(2026, 4, 14), 500.0),
                record(MaintenanceType.PREVENTIVE, LocalDate.of(2026, 3, 1), LocalDate.of(2026, 3, 1), 100.0),
                record(MaintenanceType.PREDICTIVE, LocalDate.of(2026, 5, 1), LocalDate.of(2026, 5, 1), 100.0)));

        KpiResponse k = service.compute(LocalDate.of(2026, 1, 1), LocalDate.of(2026, 6, 30));

        // 181 dias de operacion, 2 fallas -> MTBF 90,5 dias; reparaciones de 2 y 4 dias -> MTTR 3 dias
        assertThat(k.totalFailures()).isEqualTo(2);
        assertThat(k.mtbfDays()).isEqualTo(90.5);
        assertThat(k.mttrDays()).isEqualTo(3.0);
        assertThat(k.fleetAvailability()).isEqualTo(96.79);
        assertThat(k.plannedPercentage()).isEqualTo(50.0);
        assertThat(k.totalCost()).isEqualTo(1000.0);
        assertThat(k.monthly()).hasSize(6);
        assertThat(k.vehicleKpis().get(0).failures()).isEqualTo(2);
    }

    private static MaintenanceRecord record(MaintenanceType type, LocalDate planned, LocalDate completed, double cost) {
        MaintenanceRecord r = new MaintenanceRecord();
        r.setVehicleId("v1");
        r.setType(type);
        r.setPlannedDate(planned);
        r.setCompletedDate(completed);
        r.setStatus("COMPLETED");
        r.setTotalCost(cost);
        return r;
    }
}
