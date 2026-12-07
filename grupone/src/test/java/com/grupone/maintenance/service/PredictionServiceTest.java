package com.grupone.maintenance.service;

import com.grupone.maintenance.model.MaintenancePlan;
import com.grupone.maintenance.model.MaintenanceRecord;
import com.grupone.maintenance.model.MaintenanceType;
import com.grupone.maintenance.model.MileageReading;
import com.grupone.maintenance.model.Prediction;
import com.grupone.maintenance.model.PredictionSettings;
import com.grupone.maintenance.model.RiskLevel;
import com.grupone.maintenance.model.Vehicle;
import com.grupone.maintenance.repository.MaintenancePlanRepository;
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

/** PU-06: estimacion de fecha y kilometraje del proximo mantenimiento segun el plan. */
class PredictionServiceTest {

    private static final LocalDate TODAY = LocalDate.of(2026, 6, 30);
    private final Clock clock = Clock.fixed(TODAY.atStartOfDay(ZoneId.systemDefault()).toInstant(), ZoneId.systemDefault());

    private final PredictionService service = new PredictionService(
            mock(VehicleRepository.class),
            mock(MaintenanceRecordRepository.class),
            mock(MaintenancePlanRepository.class),
            mock(PredictionRepository.class),
            mock(PredictionSettingsService.class),
            clock);

    @Test
    void estimatesNextServiceFromHistoryAndUsageRate() {
        Vehicle vehicle = vehicle(14_000L,
                new MileageReading(TODAY.minusDays(40), 12_000L, null),
                new MileageReading(TODAY, 14_000L, null));
        MaintenanceRecord lastOilChange = completed(TODAY.minusDays(40), 12_000L, "Cambio de aceite y filtros");

        List<Prediction> predictions = service.computeForVehicle(vehicle, List.of(plan("Cambio de aceite y filtros", 5000, 180)),
                List.of(lastOilChange), 0.0, new PredictionSettings(), TODAY);

        Prediction p = predictions.get(0);
        assertThat(p.isBasedOnHistory()).isTrue();
        assertThat(p.getUsageKmPerDay()).isEqualTo(50.0);
        assertThat(p.getTargetKm()).isEqualTo(17_000L);
        assertThat(p.getKmRemaining()).isEqualTo(3_000L);
        assertThat(p.getDaysRemaining()).isEqualTo(60L);
        assertThat(p.getEstimatedDate()).isEqualTo(TODAY.plusDays(60));
        assertThat(p.getIntervalConsumed()).isEqualTo(0.4);
        assertThat(p.getRiskLevel()).isEqualTo(RiskLevel.LOW);
    }

    @Test
    void consumedIntervalAndFailuresProduceHighRisk() {
        Vehicle vehicle = vehicle(16_900L,
                new MileageReading(TODAY.minusDays(100), 12_000L, null),
                new MileageReading(TODAY, 16_900L, null));
        MaintenanceRecord lastService = completed(TODAY.minusDays(100), 12_000L, "Cambio de aceite y filtros");

        Prediction p = service.computeForVehicle(vehicle, List.of(plan("Cambio de aceite y filtros", 5000, 180)),
                List.of(lastService), 1.0, new PredictionSettings(), TODAY).get(0);

        assertThat(p.getIntervalConsumed()).isEqualTo(0.98);
        assertThat(p.getRiskIndex()).isGreaterThanOrEqualTo(0.85);
        assertThat(p.getRiskLevel()).isEqualTo(RiskLevel.HIGH);
    }

    @Test
    void withoutHistoryAssumesLastMultipleOfTheInterval() {
        Vehicle vehicle = vehicle(23_000L);

        Prediction p = service.computeForVehicle(vehicle, List.of(plan("Neumáticos", 10_000, 180)),
                List.of(), 0.0, new PredictionSettings(), TODAY).get(0);

        assertThat(p.isBasedOnHistory()).isFalse();
        assertThat(p.getLastServiceKm()).isEqualTo(20_000L);
        assertThat(p.getTargetKm()).isEqualTo(30_000L);
        assertThat(p.getUsageKmPerDay()).isNull();
    }

    @Test
    void normalizedFailuresIsRelativeToTheWorstVehicle() {
        assertThat(PredictionService.normalizedFailures(2, 4)).isEqualTo(0.5);
        assertThat(PredictionService.normalizedFailures(0, 0)).isEqualTo(0.0);
    }

    private static Vehicle vehicle(Long km, MileageReading... readings) {
        Vehicle v = new Vehicle();
        v.setId("v1");
        v.setPlate("AB123CD");
        v.setBrand("Toyota");
        v.setModel("Hilux");
        v.setYear(2020);
        v.setCurrentMileage(km);
        v.setStatus("ACTIVE");
        v.setMileageReadings(new java.util.ArrayList<>(List.of(readings)));
        return v;
    }

    private static MaintenanceRecord completed(LocalDate date, Long km, String component) {
        MaintenanceRecord r = new MaintenanceRecord();
        r.setVehicleId("v1");
        r.setType(MaintenanceType.PREVENTIVE);
        r.setPlannedDate(date);
        r.setCompletedDate(date);
        r.setMileageAtService(km);
        r.setStatus("COMPLETED");
        r.setComponents(List.of(component));
        return r;
    }

    private static MaintenancePlan plan(String component, int km, int days) {
        MaintenancePlan plan = new MaintenancePlan();
        plan.setId("p-" + component);
        plan.setComponent(component);
        plan.setIntervalKm(km);
        plan.setIntervalDays(days);
        return plan;
    }
}
