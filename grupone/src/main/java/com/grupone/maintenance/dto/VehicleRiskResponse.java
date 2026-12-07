package com.grupone.maintenance.dto;

import java.time.LocalDate;

/** Resumen del riesgo de un vehiculo: el componente con mayor indice de riesgo. */
public record VehicleRiskResponse(
        String vehicleId,
        String plate,
        String label,
        double riskIndex,
        String riskLevel,
        String criticalComponent,
        LocalDate nextMaintenanceDate,
        String nextComponent,
        Double usageKmPerDay
) {
}
