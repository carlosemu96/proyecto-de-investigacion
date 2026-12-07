package com.grupone.maintenance.dto;

import java.time.LocalDate;
import java.util.List;

/**
 * Indicadores clave del dashboard (HU-12) calculados sobre un periodo:
 * disponibilidad, MTBF, MTTR (Ecuaciones 3 y 4), porcentaje de mantenimiento
 * planificado y frecuencia de fallas.
 */
public record KpiResponse(
        LocalDate from,
        LocalDate to,
        long vehicles,
        long totalMaintenances,
        long totalFailures,
        double fleetAvailability,
        double mtbfDays,
        double mttrDays,
        double plannedPercentage,
        double failureFrequency,
        double totalCost,
        long highRiskVehicles,
        long mediumRiskVehicles,
        long lowRiskVehicles,
        List<MonthlyPoint> monthly,
        List<VehicleKpi> vehicleKpis
) {

    /** Mantenimientos y costo agrupados por mes. */
    public record MonthlyPoint(
            String month,
            long preventive,
            long predictive,
            long corrective,
            double cost
    ) {
    }

    /** Indicadores de confiabilidad por vehiculo. */
    public record VehicleKpi(
            String vehicleId,
            String plate,
            String label,
            long failures,
            double mtbfDays,
            double mttrDays,
            double availability,
            Double riskIndex,
            String riskLevel
    ) {
    }
}
