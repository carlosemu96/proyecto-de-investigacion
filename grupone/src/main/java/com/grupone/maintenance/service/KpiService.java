package com.grupone.maintenance.service;

import com.grupone.maintenance.dto.KpiResponse;
import com.grupone.maintenance.model.MaintenanceRecord;
import com.grupone.maintenance.model.MaintenanceType;
import com.grupone.maintenance.model.Prediction;
import com.grupone.maintenance.model.RiskLevel;
import com.grupone.maintenance.model.Vehicle;
import com.grupone.maintenance.repository.MaintenanceRecordRepository;
import com.grupone.maintenance.repository.PredictionRepository;
import com.grupone.maintenance.repository.VehicleRepository;
import org.springframework.stereotype.Service;

import java.time.Clock;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.stream.Collectors;

import static com.grupone.maintenance.service.PredictiveModel.round2;

/**
 * Calculo de los indicadores clave de desempeno del dashboard (HU-12):
 * disponibilidad de la flota, MTBF, MTTR, porcentaje de mantenimiento
 * planificado, frecuencia de fallas, costos y tendencia mensual.
 */
@Service
public class KpiService {

    private static final int DEFAULT_PERIOD_DAYS = 180;

    private final VehicleRepository vehicleRepository;
    private final MaintenanceRecordRepository maintenanceRecordRepository;
    private final PredictionRepository predictionRepository;
    private final Clock clock;

    public KpiService(VehicleRepository vehicleRepository,
                      MaintenanceRecordRepository maintenanceRecordRepository,
                      PredictionRepository predictionRepository,
                      Clock clock) {
        this.vehicleRepository = vehicleRepository;
        this.maintenanceRecordRepository = maintenanceRecordRepository;
        this.predictionRepository = predictionRepository;
        this.clock = clock;
    }

    public KpiResponse compute(LocalDate from, LocalDate to) {
        LocalDate end = to != null ? to : LocalDate.now(clock);
        LocalDate start = from != null ? from : end.minusDays(DEFAULT_PERIOD_DAYS - 1L);
        if (start.isAfter(end)) {
            throw new IllegalArgumentException("La fecha inicial no puede ser posterior a la fecha final");
        }

        List<Vehicle> vehicles = vehicleRepository.findAll();
        List<MaintenanceRecord> records = maintenanceRecordRepository.findAll().stream()
                .filter(r -> !MaintenanceRecords.isCancelled(r))
                .filter(r -> {
                    LocalDate date = MaintenanceRecords.eventDate(r);
                    return date != null && !date.isBefore(start) && !date.isAfter(end);
                })
                .toList();

        double operatingDays = ChronoUnit.DAYS.between(start, end) + 1.0;
        Map<String, List<MaintenanceRecord>> byVehicle = records.stream()
                .filter(r -> r.getVehicleId() != null)
                .collect(Collectors.groupingBy(MaintenanceRecord::getVehicleId));
        Map<String, Prediction> worstPrediction = predictionRepository.findAll().stream()
                .collect(Collectors.toMap(Prediction::getVehicleId, p -> p,
                        (a, b) -> a.getRiskIndex() >= b.getRiskIndex() ? a : b));

        List<KpiResponse.VehicleKpi> vehicleKpis = new ArrayList<>();
        for (Vehicle vehicle : vehicles) {
            List<MaintenanceRecord> vr = byVehicle.getOrDefault(vehicle.getId(), List.of());
            long failures = vr.stream().filter(MaintenanceRecords::isFailure).count();
            double mttr = averageRepairDays(vr);
            double mtbf = PredictiveModel.mtbf(operatingDays, failures);
            Prediction worst = worstPrediction.get(vehicle.getId());
            vehicleKpis.add(new KpiResponse.VehicleKpi(
                    vehicle.getId(),
                    vehicle.getPlate(),
                    vehicle.getBrand() + " " + vehicle.getModel(),
                    failures,
                    round2(mtbf),
                    round2(mttr),
                    round2(PredictiveModel.availability(mtbf, mttr)),
                    worst != null ? worst.getRiskIndex() : null,
                    worst != null ? worst.getRiskLevel().name() : null));
        }
        vehicleKpis.sort(Comparator.comparing(KpiResponse.VehicleKpi::availability));

        long totalFailures = records.stream().filter(MaintenanceRecords::isFailure).count();
        long fleetSize = vehicles.size();
        double fleetMtbf = PredictiveModel.mtbf(operatingDays * Math.max(1, fleetSize), totalFailures);
        double fleetMttr = averageRepairDays(records);
        long plannedCount = records.stream()
                .filter(r -> r.getType() == MaintenanceType.PREVENTIVE || r.getType() == MaintenanceType.PREDICTIVE)
                .count();
        double plannedPercentage = records.isEmpty() ? 0 : plannedCount * 100.0 / records.size();
        double months = Math.max(1.0, operatingDays / 30.0);
        double failureFrequency = fleetSize == 0 ? 0 : totalFailures / (double) fleetSize / months;
        double totalCost = records.stream()
                .map(MaintenanceRecord::getTotalCost)
                .filter(Objects::nonNull)
                .mapToDouble(Double::doubleValue)
                .sum();

        long high = countLevel(worstPrediction, RiskLevel.HIGH);
        long medium = countLevel(worstPrediction, RiskLevel.MEDIUM);
        long low = countLevel(worstPrediction, RiskLevel.LOW);

        return new KpiResponse(
                start,
                end,
                fleetSize,
                records.size(),
                totalFailures,
                round2(PredictiveModel.availability(fleetMtbf, fleetMttr)),
                round2(fleetMtbf),
                round2(fleetMttr),
                round2(plannedPercentage),
                round2(failureFrequency),
                round2(totalCost),
                high,
                medium,
                low,
                monthly(records, start, end),
                vehicleKpis);
    }

    private static long countLevel(Map<String, Prediction> worst, RiskLevel level) {
        return worst.values().stream().filter(p -> p.getRiskLevel() == level).count();
    }

    private static double averageRepairDays(List<MaintenanceRecord> records) {
        return records.stream()
                .filter(MaintenanceRecords::isFailure)
                .map(MaintenanceRecords::repairDays)
                .filter(Objects::nonNull)
                .mapToDouble(Double::doubleValue)
                .average()
                .orElse(0);
    }

    private static List<KpiResponse.MonthlyPoint> monthly(List<MaintenanceRecord> records, LocalDate start, LocalDate end) {
        List<KpiResponse.MonthlyPoint> points = new ArrayList<>();
        YearMonth month = YearMonth.from(start);
        YearMonth last = YearMonth.from(end);
        while (!month.isAfter(last)) {
            YearMonth current = month;
            List<MaintenanceRecord> inMonth = records.stream()
                    .filter(r -> YearMonth.from(MaintenanceRecords.eventDate(r)).equals(current))
                    .toList();
            points.add(new KpiResponse.MonthlyPoint(
                    current.toString(),
                    inMonth.stream().filter(r -> r.getType() == MaintenanceType.PREVENTIVE).count(),
                    inMonth.stream().filter(r -> r.getType() == MaintenanceType.PREDICTIVE).count(),
                    inMonth.stream().filter(r -> r.getType() == MaintenanceType.CORRECTIVE).count(),
                    round2(inMonth.stream()
                            .map(MaintenanceRecord::getTotalCost)
                            .filter(Objects::nonNull)
                            .mapToDouble(Double::doubleValue)
                            .sum())));
            month = month.plusMonths(1);
        }
        return points;
    }
}
