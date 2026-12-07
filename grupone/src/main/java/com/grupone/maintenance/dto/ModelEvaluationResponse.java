package com.grupone.maintenance.dto;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

/**
 * Resultado de la evaluacion retrospectiva (backtesting) del modelo predictivo.
 *
 * @param regression    error de la fecha y el kilometraje estimados frente al servicio real
 * @param classification matriz de confusion del nivel de riesgo frente a la necesidad real de intervencion
 */
public record ModelEvaluationResponse(
        Instant generatedAt,
        LocalDate from,
        LocalDate to,
        int leadDays,
        int horizonDays,
        String riskThreshold,
        Regression regression,
        List<ComponentMetrics> byComponent,
        List<Bucket> errorDistribution,
        Classification classification,
        List<Sample> samples,
        List<String> interpretation) {

    public record Regression(int samples, Double maeDays, Double rmseDays, Double medianAbsDays, Double biasDays,
                             Double within7, Double within15, Double within30,
                             int kmSamples, Double maeKm, Double rmseKm, Double biasKm,
                             Double precisionScore) {
    }

    public record ComponentMetrics(String component, int samples, Double maeDays, Double biasDays,
                                   Double within15, Double maeKm) {
    }

    public record Bucket(String label, int from, int to, int count) {
    }

    public record Classification(int evaluations, int truePositives, int falsePositives, int trueNegatives,
                                 int falseNegatives, Double precision, Double recall, Double specificity,
                                 Double accuracy, Double f1) {
    }

    public record Sample(String vehicleId, String plate, String vehicleLabel, String component, LocalDate previousService,
                         LocalDate asOf, LocalDate estimatedDate, LocalDate actualDate, Long errorDays,
                         Long targetKm, Long actualKm, Long errorKm, Double riskIndex, String riskLevel,
                         String maintenanceType) {
    }
}
