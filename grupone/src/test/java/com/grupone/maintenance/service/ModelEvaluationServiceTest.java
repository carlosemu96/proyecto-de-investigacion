package com.grupone.maintenance.service;

import com.grupone.maintenance.dto.ModelEvaluationResponse;
import com.grupone.maintenance.model.MaintenancePlan;
import com.grupone.maintenance.model.MaintenanceRecord;
import com.grupone.maintenance.model.MaintenanceType;
import com.grupone.maintenance.model.MileageReading;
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
import java.util.ArrayList;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;

/** PU: el backtesting reproduce la prediccion con la informacion de la fecha de corte y mide su error. */
class ModelEvaluationServiceTest {

    private static final LocalDate TODAY = LocalDate.of(2026, 6, 30);
    private static final LocalDate START = TODAY.minusDays(400);

    private final Clock clock = Clock.fixed(TODAY.atStartOfDay(ZoneId.systemDefault()).toInstant(), ZoneId.systemDefault());
    private final PredictionService predictionService = new PredictionService(mock(VehicleRepository.class),
            mock(MaintenanceRecordRepository.class), mock(MaintenancePlanRepository.class),
            mock(PredictionRepository.class), mock(PredictionSettingsService.class), clock);
    private final ModelEvaluationService service = new ModelEvaluationService(mock(VehicleRepository.class),
            mock(MaintenanceRecordRepository.class), mock(MaintenancePlanRepository.class),
            mock(PredictionSettingsService.class), predictionService, clock);

    @Test
    void steadyUsageAndPunctualServicesGiveNearZeroError() {
        Vehicle vehicle = vehicle(100);
        List<MaintenanceRecord> records = services(50, 0, 100);

        ModelEvaluationResponse result = service.evaluate(options(), List.of(vehicle), records, List.of(plan()),
                new PredictionSettings());

        assertThat(result.regression().samples()).isGreaterThanOrEqualTo(5);
        assertThat(result.regression().maeDays()).isLessThanOrEqualTo(1.0);
        assertThat(result.regression().within7()).isEqualTo(100.0);
        assertThat(result.regression().maeKm()).isLessThanOrEqualTo(100.0);
    }

    @Test
    void lateServicesProduceAPositiveBias() {
        Vehicle vehicle = vehicle(100);
        // Servicios cada 70 dias (7.000 km) en un plan de 5.000 km: siempre 20 dias tarde.
        List<MaintenanceRecord> records = services(70, 0, 100);

        ModelEvaluationResponse result = service.evaluate(options(), List.of(vehicle), records, List.of(plan()),
                new PredictionSettings());

        assertThat(result.regression().biasDays()).isGreaterThan(10.0);
        assertThat(result.interpretation()).anyMatch(line -> line.contains("Sesgo positivo"));
    }

    @Test
    void confusionMatrixCountsEveryMonthlyEvaluation() {
        Vehicle vehicle = vehicle(100);
        List<MaintenanceRecord> records = services(50, 0, 100);

        ModelEvaluationResponse.Classification c = service.evaluate(options(), List.of(vehicle), records,
                List.of(plan()), new PredictionSettings()).classification();

        assertThat(c.evaluations()).isEqualTo(c.truePositives() + c.falsePositives() + c.trueNegatives() + c.falseNegatives());
        assertThat(c.evaluations()).isGreaterThan(5);
        assertThat(c.truePositives()).isGreaterThan(0);
    }

    @Test
    void vehiclesWithoutHistoryProduceNoSamples() {
        Vehicle vehicle = new Vehicle();
        vehicle.setId("v2");
        vehicle.setPlate("SIN-DATOS");

        ModelEvaluationResponse result = service.evaluate(options(), List.of(vehicle), List.of(), List.of(plan()),
                new PredictionSettings());

        assertThat(result.regression().samples()).isZero();
        assertThat(result.classification().evaluations()).isZero();
        assertThat(result.interpretation().get(0)).contains("Aún no hay suficientes");
    }

    private static ModelEvaluationService.Options options() {
        return new ModelEvaluationService.Options(null, null, null, 30, 30, RiskLevel.MEDIUM);
    }

    private static Vehicle vehicle(int kmPerDay) {
        Vehicle v = new Vehicle();
        v.setId("v1");
        v.setPlate("TEST-01");
        v.setBrand("Toyota");
        v.setModel("Hilux");
        List<MileageReading> readings = new ArrayList<>();
        for (LocalDate d = START; !d.isAfter(TODAY); d = d.plusDays(7)) {
            readings.add(new MileageReading(d, 10_000L + kmPerDay * (d.toEpochDay() - START.toEpochDay()), "test"));
        }
        v.setMileageReadings(readings);
        v.setCurrentMileage(readings.get(readings.size() - 1).getMileage());
        return v;
    }

    private static List<MaintenanceRecord> services(int everyDays, int offset, int kmPerDay) {
        List<MaintenanceRecord> list = new ArrayList<>();
        for (LocalDate d = START.plusDays(offset); !d.isAfter(TODAY); d = d.plusDays(everyDays)) {
            MaintenanceRecord r = new MaintenanceRecord();
            r.setVehicleId("v1");
            r.setType(MaintenanceType.PREVENTIVE);
            r.setStatus("COMPLETED");
            r.setPlannedDate(d);
            r.setCompletedDate(d);
            r.setMileageAtService(10_000L + (long) kmPerDay * (d.toEpochDay() - START.toEpochDay()));
            r.setComponents(List.of("Cambio de aceite y filtros"));
            list.add(r);
        }
        return list;
    }

    private static MaintenancePlan plan() {
        MaintenancePlan p = new MaintenancePlan();
        p.setId("plan-1");
        p.setComponent("Cambio de aceite y filtros");
        p.setIntervalKm(5000);
        p.setIntervalDays(180);
        p.setActive(true);
        return p;
    }
}
