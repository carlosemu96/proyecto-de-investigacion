package com.grupone.maintenance.service;

import com.grupone.maintenance.dto.VehicleRiskResponse;
import com.grupone.maintenance.exception.ResourceNotFoundException;
import com.grupone.maintenance.model.MaintenancePlan;
import com.grupone.maintenance.model.MaintenanceRecord;
import com.grupone.maintenance.model.MileageReading;
import com.grupone.maintenance.model.Prediction;
import com.grupone.maintenance.model.PredictionSettings;
import com.grupone.maintenance.model.RiskLevel;
import com.grupone.maintenance.model.Vehicle;
import com.grupone.maintenance.repository.MaintenancePlanRepository;
import com.grupone.maintenance.repository.MaintenanceRecordRepository;
import com.grupone.maintenance.repository.PredictionRepository;
import com.grupone.maintenance.repository.VehicleRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.stream.Collectors;

/**
 * Servicio de analisis predictivo (HU-09 y HU-10). Para cada vehiculo y cada
 * componente con plan de mantenimiento estima la fecha y el kilometraje del
 * proximo servicio y calcula el indice de riesgo de falla.
 */
@Service
public class PredictionService {

    private static final Logger log = LoggerFactory.getLogger(PredictionService.class);
    private static final int FAILURE_WINDOW_DAYS = 365;

    private final VehicleRepository vehicleRepository;
    private final MaintenanceRecordRepository maintenanceRecordRepository;
    private final MaintenancePlanRepository maintenancePlanRepository;
    private final PredictionRepository predictionRepository;
    private final PredictionSettingsService settingsService;
    private final Clock clock;

    public PredictionService(VehicleRepository vehicleRepository,
                             MaintenanceRecordRepository maintenanceRecordRepository,
                             MaintenancePlanRepository maintenancePlanRepository,
                             PredictionRepository predictionRepository,
                             PredictionSettingsService settingsService,
                             Clock clock) {
        this.vehicleRepository = vehicleRepository;
        this.maintenanceRecordRepository = maintenanceRecordRepository;
        this.maintenancePlanRepository = maintenancePlanRepository;
        this.predictionRepository = predictionRepository;
        this.settingsService = settingsService;
        this.clock = clock;
    }

    /** Recalcula las predicciones de toda la flota. */
    public List<Prediction> recalculateAll() {
        LocalDate today = LocalDate.now(clock);
        PredictionSettings settings = settingsService.get();
        List<MaintenancePlan> plans = maintenancePlanRepository.findByActiveTrue();
        List<MaintenanceRecord> records = maintenanceRecordRepository.findAll();
        Map<String, Long> failures = failuresByVehicle(records, today);
        long maxFailures = failures.values().stream().mapToLong(Long::longValue).max().orElse(0);
        Map<String, List<MaintenanceRecord>> recordsByVehicle = records.stream()
                .filter(r -> r.getVehicleId() != null)
                .collect(Collectors.groupingBy(MaintenanceRecord::getVehicleId));

        List<Prediction> result = new ArrayList<>();
        predictionRepository.deleteAll();
        for (Vehicle vehicle : vehicleRepository.findAll()) {
            List<Prediction> predictions = computeForVehicle(vehicle, plans,
                    recordsByVehicle.getOrDefault(vehicle.getId(), List.of()),
                    normalizedFailures(failures.getOrDefault(vehicle.getId(), 0L), maxFailures),
                    settings, today);
            result.addAll(predictionRepository.saveAll(predictions));
        }
        log.info("Predicciones recalculadas: {} registros", result.size());
        return result;
    }

    /** Recalcula las predicciones de un vehiculo (al registrar kilometraje u ordenes). */
    public List<Prediction> recalculateVehicle(String vehicleId) {
        Vehicle vehicle = vehicleRepository.findById(vehicleId)
                .orElseThrow(() -> new ResourceNotFoundException("Vehicle not found: " + vehicleId));
        LocalDate today = LocalDate.now(clock);
        List<MaintenanceRecord> records = maintenanceRecordRepository.findAll();
        Map<String, Long> failures = failuresByVehicle(records, today);
        long maxFailures = failures.values().stream().mapToLong(Long::longValue).max().orElse(0);
        List<MaintenanceRecord> vehicleRecords = records.stream()
                .filter(r -> vehicleId.equals(r.getVehicleId()))
                .toList();

        List<Prediction> predictions = computeForVehicle(vehicle, maintenancePlanRepository.findByActiveTrue(),
                vehicleRecords, normalizedFailures(failures.getOrDefault(vehicleId, 0L), maxFailures),
                settingsService.get(), today);
        predictionRepository.deleteByVehicleId(vehicleId);
        return predictionRepository.saveAll(predictions);
    }

    public void deleteForVehicle(String vehicleId) {
        predictionRepository.deleteByVehicleId(vehicleId);
    }

    public List<Prediction> findAll(String vehicleId, RiskLevel level) {
        List<Prediction> predictions = vehicleId != null && !vehicleId.isBlank()
                ? predictionRepository.findByVehicleId(vehicleId)
                : predictionRepository.findAll();
        return predictions.stream()
                .filter(p -> level == null || p.getRiskLevel() == level)
                .sorted(Comparator.comparing(Prediction::getRiskIndex, Comparator.nullsLast(Comparator.reverseOrder())))
                .toList();
    }

    /** Resumen por vehiculo: componente de mayor riesgo y proximo mantenimiento. */
    public List<VehicleRiskResponse> vehicleRisks() {
        Map<String, List<Prediction>> byVehicle = predictionRepository.findAll().stream()
                .collect(Collectors.groupingBy(Prediction::getVehicleId));
        List<VehicleRiskResponse> result = new ArrayList<>();
        byVehicle.forEach((vehicleId, predictions) -> {
            Prediction worst = predictions.stream()
                    .max(Comparator.comparing(Prediction::getRiskIndex))
                    .orElseThrow();
            Prediction next = predictions.stream()
                    .filter(p -> p.getEstimatedDate() != null)
                    .min(Comparator.comparing(Prediction::getEstimatedDate))
                    .orElse(worst);
            result.add(new VehicleRiskResponse(
                    vehicleId,
                    worst.getPlate(),
                    worst.getVehicleLabel(),
                    worst.getRiskIndex(),
                    worst.getRiskLevel().name(),
                    worst.getComponent(),
                    next.getEstimatedDate(),
                    next.getComponent(),
                    worst.getUsageKmPerDay()));
        });
        result.sort(Comparator.comparing(VehicleRiskResponse::riskIndex).reversed());
        return result;
    }

    List<Prediction> computeForVehicle(Vehicle vehicle,
                                       List<MaintenancePlan> plans,
                                       List<MaintenanceRecord> vehicleRecords,
                                       double failureFrequency,
                                       PredictionSettings settings,
                                       LocalDate today) {
        long currentKm = vehicle.getCurrentMileage() != null ? vehicle.getCurrentMileage() : 0L;
        List<PredictiveModel.DataPoint> points = usagePoints(vehicle, vehicleRecords);
        Double usage = PredictiveModel.usageRate(points);
        LocalDate firstPointDate = points.stream()
                .map(PredictiveModel.DataPoint::date)
                .min(Comparator.naturalOrder())
                .orElse(today);

        List<Prediction> predictions = new ArrayList<>();
        for (MaintenancePlan plan : plans) {
            int intervalKm = plan.getIntervalKm();
            int intervalDays = plan.getIntervalDays();

            Optional<MaintenanceRecord> lastService = vehicleRecords.stream()
                    .filter(MaintenanceRecords::isCompleted)
                    .filter(r -> MaintenanceRecords.includesComponent(r, plan.getComponent()))
                    .filter(r -> MaintenanceRecords.eventDate(r) != null)
                    .max(Comparator.comparing(MaintenanceRecords::eventDate));

            LocalDate lastDate;
            long lastKm;
            boolean basedOnHistory = lastService.isPresent();
            if (basedOnHistory) {
                MaintenanceRecord record = lastService.get();
                lastDate = MaintenanceRecords.eventDate(record);
                if (record.getMileageAtService() != null && record.getMileageAtService() > 0) {
                    lastKm = record.getMileageAtService();
                } else if (usage != null) {
                    lastKm = Math.max(0, currentKm - Math.round(usage * ChronoUnit.DAYS.between(lastDate, today)));
                } else {
                    lastKm = currentKm;
                }
            } else {
                // Sin historial del componente: se asume el ultimo multiplo del intervalo.
                lastKm = (currentKm / intervalKm) * intervalKm;
                if (usage != null) {
                    lastDate = today.minusDays(Math.round((currentKm - lastKm) / usage));
                } else {
                    lastDate = firstPointDate;
                }
            }
            if (lastDate.isAfter(today)) {
                lastDate = today;
            }

            long kmSince = Math.max(0, currentKm - lastKm);
            long daysSince = Math.max(0, ChronoUnit.DAYS.between(lastDate, today));
            long targetKm = lastKm + intervalKm;
            long kmRemaining = targetKm - currentKm;
            long days = PredictiveModel.daysRemaining(kmRemaining, usage, intervalDays - daysSince);
            double consumed = PredictiveModel.intervalConsumed(kmSince, intervalKm, daysSince, intervalDays);
            double risk = PredictiveModel.riskIndex(consumed, failureFrequency,
                    settings.getIntervalWeight(), settings.getFailureWeight());

            Prediction p = new Prediction();
            p.setVehicleId(vehicle.getId());
            p.setPlate(vehicle.getPlate());
            p.setVehicleLabel(vehicle.getBrand() + " " + vehicle.getModel());
            p.setComponent(plan.getComponent());
            p.setPlanId(plan.getId());
            p.setIntervalKm(intervalKm);
            p.setIntervalDays(intervalDays);
            p.setLastServiceDate(lastDate);
            p.setLastServiceKm(lastKm);
            p.setBasedOnHistory(basedOnHistory);
            p.setCurrentKm(currentKm);
            p.setUsageKmPerDay(usage != null ? PredictiveModel.round2(usage) : null);
            p.setTargetKm(targetKm);
            p.setKmRemaining(kmRemaining);
            p.setDaysRemaining(days);
            p.setEstimatedDate(today.plusDays(days));
            p.setEstimatedKm(usage != null ? Math.max(lastKm, currentKm + Math.round(usage * days)) : targetKm);
            p.setIntervalConsumed(PredictiveModel.round2(consumed));
            p.setFailureFrequency(PredictiveModel.round2(failureFrequency));
            p.setRiskIndex(PredictiveModel.round2(risk));
            p.setRiskLevel(PredictiveModel.classify(risk, settings.getMediumThreshold(), settings.getHighThreshold()));
            p.setCalculatedAt(Instant.now(clock));
            predictions.add(p);
        }
        return predictions;
    }

    /** Puntos (fecha, km) a partir de las lecturas de odometro y de los km registrados en las ordenes. */
    private List<PredictiveModel.DataPoint> usagePoints(Vehicle vehicle, List<MaintenanceRecord> records) {
        Map<LocalDate, Long> byDate = new HashMap<>();
        for (MileageReading reading : vehicle.getMileageReadings()) {
            if (reading.getDate() != null && reading.getMileage() != null) {
                byDate.merge(reading.getDate(), reading.getMileage(), Math::max);
            }
        }
        for (MaintenanceRecord record : records) {
            LocalDate date = MaintenanceRecords.eventDate(record);
            if (date != null && record.getMileageAtService() != null && record.getMileageAtService() > 0
                    && !MaintenanceRecords.isCancelled(record)) {
                byDate.merge(date, record.getMileageAtService(), Math::max);
            }
        }
        return byDate.entrySet().stream()
                .map(e -> new PredictiveModel.DataPoint(e.getKey(), e.getValue()))
                .toList();
    }

    private Map<String, Long> failuresByVehicle(List<MaintenanceRecord> records, LocalDate today) {
        LocalDate since = today.minusDays(FAILURE_WINDOW_DAYS);
        return records.stream()
                .filter(MaintenanceRecords::isFailure)
                .filter(r -> r.getVehicleId() != null)
                .filter(r -> {
                    LocalDate date = MaintenanceRecords.eventDate(r);
                    return date != null && !date.isBefore(since);
                })
                .collect(Collectors.groupingBy(MaintenanceRecord::getVehicleId, Collectors.counting()));
    }

    /** Frecuencia de fallas normalizada Ff respecto al vehiculo con mas fallas de la flota. */
    static double normalizedFailures(long vehicleFailures, long maxFailures) {
        if (maxFailures <= 0) {
            return 0;
        }
        return (double) vehicleFailures / maxFailures;
    }
}
