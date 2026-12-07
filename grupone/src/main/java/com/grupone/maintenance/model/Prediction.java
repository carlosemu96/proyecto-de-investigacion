package com.grupone.maintenance.model;

import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.index.Indexed;
import org.springframework.data.mongodb.core.mapping.Document;

import java.time.Instant;
import java.time.LocalDate;

/** Prediccion del proximo mantenimiento de un componente de un vehiculo (HU-09 y HU-10). */
@Document(collection = "predictions")
public class Prediction {

    @Id
    private String id;

    @Indexed
    private String vehicleId;

    private String plate;

    private String vehicleLabel;

    private String component;

    private String planId;

    private Integer intervalKm;

    private Integer intervalDays;

    private LocalDate lastServiceDate;

    private Long lastServiceKm;

    /** true si el ultimo servicio proviene del historial; false si fue estimado. */
    private boolean basedOnHistory;

    private Long currentKm;

    /** Tasa de uso u (km/dia) estimada por regresion lineal (Ecuacion 1); null si no hay datos suficientes. */
    private Double usageKmPerDay;

    private Long targetKm;

    private Long kmRemaining;

    /** Dias restantes d (Ecuacion 2). Negativo si el servicio esta vencido. */
    private Long daysRemaining;

    private LocalDate estimatedDate;

    private Long estimatedKm;

    /** Porcentaje consumido del intervalo C (0 a 1). */
    private Double intervalConsumed;

    /** Frecuencia de fallas normalizada Ff (0 a 1). */
    private Double failureFrequency;

    /** Indice de riesgo IR = w1*C + w2*Ff (Ecuacion 5). */
    private Double riskIndex;

    private RiskLevel riskLevel;

    private Instant calculatedAt;

    public String getId() {
        return id;
    }

    public void setId(String id) {
        this.id = id;
    }

    public String getVehicleId() {
        return vehicleId;
    }

    public void setVehicleId(String vehicleId) {
        this.vehicleId = vehicleId;
    }

    public String getPlate() {
        return plate;
    }

    public void setPlate(String plate) {
        this.plate = plate;
    }

    public String getVehicleLabel() {
        return vehicleLabel;
    }

    public void setVehicleLabel(String vehicleLabel) {
        this.vehicleLabel = vehicleLabel;
    }

    public String getComponent() {
        return component;
    }

    public void setComponent(String component) {
        this.component = component;
    }

    public String getPlanId() {
        return planId;
    }

    public void setPlanId(String planId) {
        this.planId = planId;
    }

    public Integer getIntervalKm() {
        return intervalKm;
    }

    public void setIntervalKm(Integer intervalKm) {
        this.intervalKm = intervalKm;
    }

    public Integer getIntervalDays() {
        return intervalDays;
    }

    public void setIntervalDays(Integer intervalDays) {
        this.intervalDays = intervalDays;
    }

    public LocalDate getLastServiceDate() {
        return lastServiceDate;
    }

    public void setLastServiceDate(LocalDate lastServiceDate) {
        this.lastServiceDate = lastServiceDate;
    }

    public Long getLastServiceKm() {
        return lastServiceKm;
    }

    public void setLastServiceKm(Long lastServiceKm) {
        this.lastServiceKm = lastServiceKm;
    }

    public boolean isBasedOnHistory() {
        return basedOnHistory;
    }

    public void setBasedOnHistory(boolean basedOnHistory) {
        this.basedOnHistory = basedOnHistory;
    }

    public Long getCurrentKm() {
        return currentKm;
    }

    public void setCurrentKm(Long currentKm) {
        this.currentKm = currentKm;
    }

    public Double getUsageKmPerDay() {
        return usageKmPerDay;
    }

    public void setUsageKmPerDay(Double usageKmPerDay) {
        this.usageKmPerDay = usageKmPerDay;
    }

    public Long getTargetKm() {
        return targetKm;
    }

    public void setTargetKm(Long targetKm) {
        this.targetKm = targetKm;
    }

    public Long getKmRemaining() {
        return kmRemaining;
    }

    public void setKmRemaining(Long kmRemaining) {
        this.kmRemaining = kmRemaining;
    }

    public Long getDaysRemaining() {
        return daysRemaining;
    }

    public void setDaysRemaining(Long daysRemaining) {
        this.daysRemaining = daysRemaining;
    }

    public LocalDate getEstimatedDate() {
        return estimatedDate;
    }

    public void setEstimatedDate(LocalDate estimatedDate) {
        this.estimatedDate = estimatedDate;
    }

    public Long getEstimatedKm() {
        return estimatedKm;
    }

    public void setEstimatedKm(Long estimatedKm) {
        this.estimatedKm = estimatedKm;
    }

    public Double getIntervalConsumed() {
        return intervalConsumed;
    }

    public void setIntervalConsumed(Double intervalConsumed) {
        this.intervalConsumed = intervalConsumed;
    }

    public Double getFailureFrequency() {
        return failureFrequency;
    }

    public void setFailureFrequency(Double failureFrequency) {
        this.failureFrequency = failureFrequency;
    }

    public Double getRiskIndex() {
        return riskIndex;
    }

    public void setRiskIndex(Double riskIndex) {
        this.riskIndex = riskIndex;
    }

    public RiskLevel getRiskLevel() {
        return riskLevel;
    }

    public void setRiskLevel(RiskLevel riskLevel) {
        this.riskLevel = riskLevel;
    }

    public Instant getCalculatedAt() {
        return calculatedAt;
    }

    public void setCalculatedAt(Instant calculatedAt) {
        this.calculatedAt = calculatedAt;
    }
}
