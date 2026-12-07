package com.grupone.maintenance.service;

import com.grupone.maintenance.dto.ModelEvaluationResponse;
import com.grupone.maintenance.dto.ModelEvaluationResponse.Bucket;
import com.grupone.maintenance.dto.ModelEvaluationResponse.Classification;
import com.grupone.maintenance.dto.ModelEvaluationResponse.ComponentMetrics;
import com.grupone.maintenance.dto.ModelEvaluationResponse.Regression;
import com.grupone.maintenance.dto.ModelEvaluationResponse.Sample;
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
import com.grupone.maintenance.repository.VehicleRepository;
import org.springframework.stereotype.Service;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.stream.Collectors;

/**
 * Mide la precision del modelo predictivo con datos historicos (backtesting).
 *
 * <p><b>Error de estimacion.</b> Para cada servicio preventivo o predictivo
 * completado de un componente que tenga un servicio anterior, se "retrocede el reloj" a una fecha de corte
 * (por defecto 30 dias antes del servicio real), se recalcula la prediccion
 * solo con la informacion disponible en ese momento y se compara la fecha y el
 * kilometraje estimados con los reales: MAE, RMSE, mediana, sesgo y porcentaje
 * de aciertos dentro de &plusmn;7, 15 y 30 dias.</p>
 *
 * <p><b>Clasificacion del riesgo.</b> El primer dia de cada mes se calcula el
 * nivel de riesgo de cada vehiculo y componente; se considera alerta positiva
 * cuando el riesgo alcanza el umbral elegido y evento real cuando el componente
 * recibio un servicio o una reparacion en los dias siguientes (horizonte). Con
 * ello se arma la matriz de confusion y las metricas de precision, exhaustividad
 * (recall), especificidad, exactitud y F1.</p>
 */
@Service
public class ModelEvaluationService {

    private static final int FAILURE_WINDOW_DAYS = 365;

    private final VehicleRepository vehicleRepository;
    private final MaintenanceRecordRepository maintenanceRecordRepository;
    private final MaintenancePlanRepository maintenancePlanRepository;
    private final PredictionSettingsService settingsService;
    private final PredictionService predictionService;
    private final Clock clock;

    public ModelEvaluationService(VehicleRepository vehicleRepository,
                                  MaintenanceRecordRepository maintenanceRecordRepository,
                                  MaintenancePlanRepository maintenancePlanRepository,
                                  PredictionSettingsService settingsService,
                                  PredictionService predictionService,
                                  Clock clock) {
        this.vehicleRepository = vehicleRepository;
        this.maintenanceRecordRepository = maintenanceRecordRepository;
        this.maintenancePlanRepository = maintenancePlanRepository;
        this.settingsService = settingsService;
        this.predictionService = predictionService;
        this.clock = clock;
    }

    /** Parametros de la evaluacion; los nulos toman el valor por defecto. */
    public record Options(LocalDate from, LocalDate to, String vehicleId, Integer leadDays, Integer horizonDays,
                          RiskLevel threshold) {
    }

    public ModelEvaluationResponse evaluate(Options options) {
        return evaluate(options, vehicleRepository.findAll(), maintenanceRecordRepository.findAll(),
                maintenancePlanRepository.findByActiveTrue(), settingsService.get());
    }

    ModelEvaluationResponse evaluate(Options o, List<Vehicle> vehicles, List<MaintenanceRecord> records,
                                     List<MaintenancePlan> plans, PredictionSettings settings) {
        LocalDate today = LocalDate.now(clock);
        int lead = o.leadDays() != null && o.leadDays() > 0 ? o.leadDays() : 30;
        int horizon = o.horizonDays() != null && o.horizonDays() > 0 ? o.horizonDays() : 30;
        RiskLevel threshold = o.threshold() != null && o.threshold() != RiskLevel.LOW ? o.threshold() : RiskLevel.MEDIUM;

        List<Vehicle> scope = vehicles.stream()
                .filter(v -> o.vehicleId() == null || o.vehicleId().isBlank() || o.vehicleId().equals(v.getId()))
                .toList();
        Map<String, List<MaintenanceRecord>> byVehicle = records.stream()
                .filter(r -> r.getVehicleId() != null)
                .collect(Collectors.groupingBy(MaintenanceRecord::getVehicleId));

        List<Sample> samples = new ArrayList<>();
        for (Vehicle vehicle : scope) {
            List<MaintenanceRecord> history = byVehicle.getOrDefault(vehicle.getId(), List.of());
            for (MaintenancePlan plan : plans) {
                samples.addAll(backtest(vehicle, plan, history, records, plans, settings, lead, o.from(), o.to()));
            }
        }
        samples.sort(Comparator.comparing(Sample::actualDate).thenComparing(Sample::plate, Comparator.nullsLast(Comparator.naturalOrder())));

        Classification classification = classify(scope, byVehicle, records, plans, settings, horizon, threshold,
                o.from(), o.to() != null && o.to().isBefore(today) ? o.to() : today);

        Regression regression = regression(samples);
        List<ComponentMetrics> byComponent = samples.stream()
                .collect(Collectors.groupingBy(Sample::component, LinkedHashMap::new, Collectors.toList()))
                .entrySet().stream()
                .map(e -> {
                    Regression r = regression(e.getValue());
                    return new ComponentMetrics(e.getKey(), r.samples(), r.maeDays(), r.biasDays(), r.within15(), r.maeKm());
                })
                .sorted(Comparator.comparing(ComponentMetrics::samples).reversed())
                .toList();

        return new ModelEvaluationResponse(Instant.now(clock), o.from(), o.to(), lead, horizon, threshold.name(),
                regression, byComponent, distribution(samples), classification, samples,
                interpretation(regression, classification, threshold, horizon));
    }

    // ------------------------------------------------------------ backtesting de fechas

    private List<Sample> backtest(Vehicle vehicle, MaintenancePlan plan, List<MaintenanceRecord> history,
                                  List<MaintenanceRecord> allRecords, List<MaintenancePlan> plans,
                                  PredictionSettings settings, int lead, LocalDate from, LocalDate to) {
        List<MaintenanceRecord> services = history.stream()
                .filter(MaintenanceRecords::isCompleted)
                .filter(r -> MaintenanceRecords.includesComponent(r, plan.getComponent()))
                .filter(r -> MaintenanceRecords.eventDate(r) != null)
                .sorted(Comparator.comparing(MaintenanceRecords::eventDate))
                .toList();
        List<Sample> result = new ArrayList<>();
        for (int i = 1; i < services.size(); i++) {
            MaintenanceRecord actual = services.get(i);
            if (actual.getType() == MaintenanceType.CORRECTIVE) {
                // Las fallas imprevistas no son servicios planificables; se evaluan en la matriz de confusion.
                continue;
            }
            LocalDate actualDate = MaintenanceRecords.eventDate(actual);
            LocalDate previousDate = MaintenanceRecords.eventDate(services.get(i - 1));
            if ((from != null && actualDate.isBefore(from)) || (to != null && actualDate.isAfter(to))) {
                continue;
            }
            LocalDate asOf = actualDate.minusDays(lead);
            if (!asOf.isAfter(previousDate)) {
                asOf = previousDate.plusDays(1);
            }
            if (!asOf.isBefore(actualDate)) {
                continue;
            }
            Optional<Prediction> prediction = predictAt(vehicle, plan, history, allRecords, plans, settings, asOf);
            if (prediction.isEmpty()) {
                continue;
            }
            Prediction p = prediction.get();
            long errorDays = ChronoUnit.DAYS.between(p.getEstimatedDate(), actualDate);
            Long actualKm = actual.getMileageAtService() != null && actual.getMileageAtService() > 0
                    ? actual.getMileageAtService() : null;
            Long errorKm = actualKm != null && p.getTargetKm() != null ? actualKm - p.getTargetKm() : null;
            result.add(new Sample(vehicle.getId(), vehicle.getPlate(), vehicle.getBrand() + " " + vehicle.getModel(),
                    plan.getComponent(), previousDate, asOf, p.getEstimatedDate(), actualDate, errorDays,
                    p.getTargetKm(), actualKm, errorKm, p.getRiskIndex(),
                    p.getRiskLevel() != null ? p.getRiskLevel().name() : null,
                    actual.getType() != null ? actual.getType().name() : null));
        }
        return result;
    }

    /** Prediccion de un componente usando solo la informacion conocida en la fecha de corte. */
    private Optional<Prediction> predictAt(Vehicle vehicle, MaintenancePlan plan, List<MaintenanceRecord> history,
                                           List<MaintenanceRecord> allRecords, List<MaintenancePlan> plans,
                                           PredictionSettings settings, LocalDate asOf) {
        Optional<Vehicle> snapshot = snapshot(vehicle, history, asOf);
        if (snapshot.isEmpty()) {
            return Optional.empty();
        }
        List<MaintenanceRecord> known = knownAt(history, asOf);
        double ff = failureFrequencyAt(vehicle.getId(), allRecords, asOf);
        return predictionService.computeForVehicle(snapshot.get(), List.of(plan), known, ff, settings, asOf)
                .stream().findFirst();
    }

    // ------------------------------------------------------------ matriz de confusion

    private Classification classify(List<Vehicle> vehicles, Map<String, List<MaintenanceRecord>> byVehicle,
                                    List<MaintenanceRecord> allRecords, List<MaintenancePlan> plans,
                                    PredictionSettings settings, int horizon, RiskLevel threshold,
                                    LocalDate from, LocalDate to) {
        int tp = 0;
        int fp = 0;
        int tn = 0;
        int fn = 0;
        LocalDate lastCut = to.minusDays(horizon);
        for (Vehicle vehicle : vehicles) {
            List<MaintenanceRecord> history = byVehicle.getOrDefault(vehicle.getId(), List.of());
            LocalDate firstData = firstDataDate(vehicle, history);
            if (firstData == null) {
                continue;
            }
            // Se deja un periodo de calentamiento de 60 dias para estimar la tasa de uso.
            LocalDate cut = firstData.plusDays(60).withDayOfMonth(1).plusMonths(1);
            if (from != null && cut.isBefore(from)) {
                cut = from.withDayOfMonth(1);
                if (cut.isBefore(from)) {
                    cut = cut.plusMonths(1);
                }
            }
            for (; !cut.isAfter(lastCut); cut = cut.plusMonths(1)) {
                Optional<Vehicle> snapshot = snapshot(vehicle, history, cut);
                if (snapshot.isEmpty()) {
                    continue;
                }
                List<MaintenanceRecord> known = knownAt(history, cut);
                double ff = failureFrequencyAt(vehicle.getId(), allRecords, cut);
                List<Prediction> predictions = predictionService.computeForVehicle(snapshot.get(), plans, known, ff,
                        settings, cut);
                for (Prediction p : predictions) {
                    boolean predicted = p.getRiskLevel() != null && p.getRiskLevel().ordinal() >= threshold.ordinal();
                    boolean happened = intervened(history, p.getComponent(), cut, cut.plusDays(horizon));
                    if (predicted && happened) {
                        tp++;
                    } else if (predicted) {
                        fp++;
                    } else if (happened) {
                        fn++;
                    } else {
                        tn++;
                    }
                }
            }
        }
        int total = tp + fp + tn + fn;
        return new Classification(total, tp, fp, tn, fn,
                ratio(tp, tp + fp), ratio(tp, tp + fn), ratio(tn, tn + fp), ratio(tp + tn, total),
                f1(ratio(tp, tp + fp), ratio(tp, tp + fn)));
    }

    /** Hubo servicio completado o reparacion correctiva del componente en (desde, hasta]. */
    private static boolean intervened(List<MaintenanceRecord> history, String component, LocalDate from, LocalDate to) {
        return history.stream()
                .filter(r -> MaintenanceRecords.isCompleted(r) || MaintenanceRecords.isFailure(r))
                .filter(r -> MaintenanceRecords.includesComponent(r, component))
                .map(MaintenanceRecords::eventDate)
                .filter(Objects::nonNull)
                .anyMatch(d -> d.isAfter(from) && !d.isAfter(to));
    }

    // ------------------------------------------------------------ instantaneas en el tiempo

    /** Copia del vehiculo con las lecturas y el kilometraje conocidos en la fecha de corte. */
    static Optional<Vehicle> snapshot(Vehicle vehicle, List<MaintenanceRecord> history, LocalDate asOf) {
        List<MileageReading> readings = vehicle.getMileageReadings() == null ? List.of()
                : vehicle.getMileageReadings().stream()
                .filter(r -> r.getDate() != null && r.getMileage() != null && !r.getDate().isAfter(asOf))
                .toList();
        long km = readings.stream().mapToLong(MileageReading::getMileage).max().orElse(0);
        for (MaintenanceRecord r : knownAt(history, asOf)) {
            if (r.getMileageAtService() != null && !MaintenanceRecords.isCancelled(r)) {
                km = Math.max(km, r.getMileageAtService());
            }
        }
        if (km <= 0) {
            return Optional.empty();
        }
        Vehicle copy = new Vehicle();
        copy.setId(vehicle.getId());
        copy.setPlate(vehicle.getPlate());
        copy.setBrand(vehicle.getBrand());
        copy.setModel(vehicle.getModel());
        copy.setYear(vehicle.getYear());
        copy.setStatus(vehicle.getStatus());
        copy.setCurrentMileage(km);
        copy.setMileageReadings(new ArrayList<>(readings));
        return Optional.of(copy);
    }

    static List<MaintenanceRecord> knownAt(List<MaintenanceRecord> history, LocalDate asOf) {
        return history.stream()
                .filter(r -> {
                    LocalDate d = MaintenanceRecords.eventDate(r);
                    return d != null && !d.isAfter(asOf);
                })
                .toList();
    }

    private static LocalDate firstDataDate(Vehicle vehicle, List<MaintenanceRecord> history) {
        List<LocalDate> dates = new ArrayList<>();
        if (vehicle.getMileageReadings() != null) {
            vehicle.getMileageReadings().stream().map(MileageReading::getDate).filter(Objects::nonNull).forEach(dates::add);
        }
        history.stream().map(MaintenanceRecords::eventDate).filter(Objects::nonNull).forEach(dates::add);
        return dates.stream().min(Comparator.naturalOrder()).orElse(null);
    }

    /** Ff normalizada con las fallas de los 365 dias previos a la fecha de corte. */
    private static double failureFrequencyAt(String vehicleId, List<MaintenanceRecord> records, LocalDate asOf) {
        LocalDate since = asOf.minusDays(FAILURE_WINDOW_DAYS);
        Map<String, Long> failures = new HashMap<>();
        for (MaintenanceRecord r : records) {
            LocalDate d = MaintenanceRecords.eventDate(r);
            if (r.getVehicleId() != null && MaintenanceRecords.isFailure(r) && d != null
                    && !d.isBefore(since) && !d.isAfter(asOf)) {
                failures.merge(r.getVehicleId(), 1L, Long::sum);
            }
        }
        long max = failures.values().stream().mapToLong(Long::longValue).max().orElse(0);
        return PredictionService.normalizedFailures(failures.getOrDefault(vehicleId, 0L), max);
    }

    // ------------------------------------------------------------ metricas

    static Regression regression(List<Sample> samples) {
        int n = samples.size();
        if (n == 0) {
            return new Regression(0, null, null, null, null, null, null, null, 0, null, null, null, null);
        }
        List<Long> errors = samples.stream().map(Sample::errorDays).toList();
        double mae = errors.stream().mapToLong(Math::abs).average().orElse(0);
        double rmse = Math.sqrt(errors.stream().mapToDouble(e -> (double) e * e).average().orElse(0));
        double bias = errors.stream().mapToLong(Long::longValue).average().orElse(0);
        List<Long> abs = errors.stream().map(Math::abs).sorted().toList();
        double median = n % 2 == 1 ? abs.get(n / 2) : (abs.get(n / 2 - 1) + abs.get(n / 2)) / 2.0;

        List<Long> kmErrors = samples.stream().map(Sample::errorKm).filter(Objects::nonNull).toList();
        Double maeKm = kmErrors.isEmpty() ? null : round(kmErrors.stream().mapToLong(Math::abs).average().orElse(0));
        Double rmseKm = kmErrors.isEmpty() ? null
                : round(Math.sqrt(kmErrors.stream().mapToDouble(e -> (double) e * e).average().orElse(0)));
        Double biasKm = kmErrors.isEmpty() ? null : round(kmErrors.stream().mapToLong(Long::longValue).average().orElse(0));
        Double within15 = pct(errors, 15);
        return new Regression(n, round(mae), round(rmse), round(median), round(bias),
                pct(errors, 7), within15, pct(errors, 30), kmErrors.size(), maeKm, rmseKm, biasKm, within15);
    }

    private static Double pct(List<Long> errors, int days) {
        long ok = errors.stream().filter(e -> Math.abs(e) <= days).count();
        return round(100.0 * ok / errors.size());
    }

    static List<Bucket> distribution(List<Sample> samples) {
        int[][] ranges = {{Integer.MIN_VALUE, -61}, {-60, -31}, {-30, -16}, {-15, -8}, {-7, 7}, {8, 15}, {16, 30},
                {31, 60}, {61, Integer.MAX_VALUE}};
        String[] labels = {"< -60", "-60 a -31", "-30 a -16", "-15 a -8", "±7", "8 a 15", "16 a 30", "31 a 60", "> 60"};
        List<Bucket> buckets = new ArrayList<>();
        for (int i = 0; i < ranges.length; i++) {
            int lo = ranges[i][0];
            int hi = ranges[i][1];
            int count = (int) samples.stream().filter(s -> s.errorDays() >= lo && s.errorDays() <= hi).count();
            buckets.add(new Bucket(labels[i], lo, hi, count));
        }
        return buckets;
    }

    private static List<String> interpretation(Regression r, Classification c, RiskLevel threshold, int horizon) {
        List<String> lines = new ArrayList<>();
        if (r.samples() == 0) {
            lines.add("Aún no hay suficientes servicios repetidos por componente para medir el error de fechas. "
                    + "Se necesitan al menos dos servicios completados del mismo componente en un vehículo.");
        } else {
            lines.add(String.format("En %d servicios evaluados la fecha estimada se desvió en promedio %.1f días "
                    + "(RMSE %.1f días); el %.1f %% de las estimaciones cayó dentro de ±15 días.",
                    r.samples(), r.maeDays(), r.rmseDays(), r.within15()));
            if (r.biasDays() > 3) {
                lines.add(String.format("Sesgo positivo de %.1f días: los servicios se hicieron después de lo estimado "
                        + "(el modelo es conservador y avisa con anticipación).", r.biasDays()));
            } else if (r.biasDays() < -3) {
                lines.add(String.format("Sesgo negativo de %.1f días: los servicios se hicieron antes de lo estimado; "
                        + "conviene reducir los intervalos del plan o revisar la tasa de uso.", r.biasDays()));
            } else {
                lines.add("El sesgo es bajo: el modelo no tiende a adelantarse ni a atrasarse.");
            }
        }
        if (c.evaluations() > 0 && c.recall() != null) {
            lines.add(String.format("Con umbral %s y horizonte de %d días el modelo detectó el %.1f %% de las "
                    + "intervenciones reales (recall) con una precisión de %s.",
                    threshold == RiskLevel.HIGH ? "ALTO" : "MEDIO", horizon, c.recall(),
                    c.precision() == null ? "N/D" : String.format("%.1f %%", c.precision())));
        }
        return lines;
    }

    private static Double ratio(int numerator, int denominator) {
        return denominator == 0 ? null : round(100.0 * numerator / denominator);
    }

    private static Double f1(Double precision, Double recall) {
        if (precision == null || recall == null || precision + recall == 0) {
            return null;
        }
        return round(2 * precision * recall / (precision + recall));
    }

    private static double round(double value) {
        return Math.round(value * 100.0) / 100.0;
    }
}
