package com.grupone.maintenance.service;

import com.grupone.maintenance.model.RiskLevel;

import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.Comparator;
import java.util.List;

/**
 * Formulas del modelo de analisis predictivo descritas en el Capitulo IV.
 * Son funciones puras para poder probarlas de forma aislada.
 */
public final class PredictiveModel {

    private PredictiveModel() {
    }

    /** Punto (fecha, kilometraje) usado para estimar la tasa de uso. */
    public record DataPoint(LocalDate date, long mileage) {
    }

    /**
     * Ecuacion 1. Tasa de uso diario u (km/dia) como la pendiente de la recta de
     * minimos cuadrados entre los dias transcurridos (x) y el kilometraje (y):
     * u = [n*Sxy - Sx*Sy] / [n*Sx2 - (Sx)^2].
     *
     * @return la pendiente, o null si hay menos de dos fechas distintas o la pendiente no es positiva
     */
    public static Double usageRate(List<DataPoint> points) {
        if (points == null || points.size() < 2) {
            return null;
        }
        List<DataPoint> sorted = points.stream()
                .sorted(Comparator.comparing(DataPoint::date))
                .toList();
        LocalDate origin = sorted.get(0).date();
        int n = sorted.size();
        double sumX = 0;
        double sumY = 0;
        double sumXY = 0;
        double sumX2 = 0;
        for (DataPoint point : sorted) {
            double x = ChronoUnit.DAYS.between(origin, point.date());
            double y = point.mileage();
            sumX += x;
            sumY += y;
            sumXY += x * y;
            sumX2 += x * x;
        }
        double denominator = n * sumX2 - sumX * sumX;
        if (denominator == 0) {
            return null;
        }
        double slope = (n * sumXY - sumX * sumY) / denominator;
        return slope > 0 ? slope : null;
    }

    /**
     * Ecuacion 2. Dias restantes d = min[(Km - Ka) / u ; Di - Dt].
     * Si no se conoce la tasa de uso solo se aplica el criterio de tiempo.
     */
    public static long daysRemaining(long kmToTarget, Double usageKmPerDay, long daysToIntervalEnd) {
        if (usageKmPerDay == null || usageKmPerDay <= 0) {
            return daysToIntervalEnd;
        }
        long byKm = (long) Math.floor(kmToTarget / usageKmPerDay);
        return Math.min(byKm, daysToIntervalEnd);
    }

    /** Porcentaje consumido del intervalo C (0 a 1), el mayor entre el criterio de km y el de dias. */
    public static double intervalConsumed(long kmSinceService, int intervalKm, long daysSinceService, int intervalDays) {
        double byKm = intervalKm > 0 ? (double) Math.max(0, kmSinceService) / intervalKm : 0;
        double byDays = intervalDays > 0 ? (double) Math.max(0, daysSinceService) / intervalDays : 0;
        return clamp(Math.max(byKm, byDays));
    }

    /** Ecuacion 5. Indice de riesgo IR = w1*C + w2*Ff, acotado entre 0 y 1. */
    public static double riskIndex(double intervalConsumed, double failureFrequency, double w1, double w2) {
        return clamp(w1 * intervalConsumed + w2 * failureFrequency);
    }

    /** Clasificacion del indice: bajo (IR < medio), medio (medio <= IR < alto) o alto (IR >= alto). */
    public static RiskLevel classify(double riskIndex, double mediumThreshold, double highThreshold) {
        if (riskIndex >= highThreshold) {
            return RiskLevel.HIGH;
        }
        if (riskIndex >= mediumThreshold) {
            return RiskLevel.MEDIUM;
        }
        return RiskLevel.LOW;
    }

    /** Ecuacion 3. MTBF = tiempo de operacion / numero de fallas. Sin fallas, el MTBF es el periodo completo. */
    public static double mtbf(double operatingDays, long failures) {
        if (failures <= 0) {
            return operatingDays;
        }
        return operatingDays / failures;
    }

    /** Ecuacion 4. Disponibilidad A = MTBF / (MTBF + MTTR) x 100. */
    public static double availability(double mtbf, double mttr) {
        double total = mtbf + mttr;
        if (total <= 0) {
            return 100.0;
        }
        return mtbf / total * 100.0;
    }

    public static double round2(double value) {
        return Math.round(value * 100.0) / 100.0;
    }

    private static double clamp(double value) {
        if (Double.isNaN(value)) {
            return 0;
        }
        return Math.max(0, Math.min(1, value));
    }
}
