package com.grupone.maintenance.model;

import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.mapping.Document;

/**
 * Parametros del modelo predictivo configurables por el administrador:
 * pesos w1 y w2 del indice de riesgo (Ecuacion 5), umbrales de clasificacion
 * y anticipacion de las alertas.
 */
@Document(collection = "prediction_settings")
public class PredictionSettings {

    public static final String DEFAULT_ID = "default";

    @Id
    private String id = DEFAULT_ID;

    /** w1: peso del porcentaje consumido del intervalo (C). */
    @NotNull
    @DecimalMin("0.0")
    @DecimalMax("1.0")
    private Double intervalWeight = 0.7;

    /** w2: peso de la frecuencia de fallas normalizada (Ff). */
    @NotNull
    @DecimalMin("0.0")
    @DecimalMax("1.0")
    private Double failureWeight = 0.3;

    /** Limite inferior del riesgo medio. */
    @NotNull
    @DecimalMin("0.0")
    @DecimalMax("1.0")
    private Double mediumThreshold = 0.60;

    /** Limite inferior del riesgo alto. */
    @NotNull
    @DecimalMin("0.0")
    @DecimalMax("1.0")
    private Double highThreshold = 0.85;

    /** Dias de anticipacion para la alerta de mantenimiento proximo. */
    @NotNull
    @Min(0)
    private Integer upcomingDays = 7;

    /** Kilometros de anticipacion para la alerta de mantenimiento proximo. */
    @NotNull
    @Min(0)
    private Integer upcomingKm = 500;

    public String getId() {
        return id;
    }

    public void setId(String id) {
        this.id = id;
    }

    public Double getIntervalWeight() {
        return intervalWeight;
    }

    public void setIntervalWeight(Double intervalWeight) {
        this.intervalWeight = intervalWeight;
    }

    public Double getFailureWeight() {
        return failureWeight;
    }

    public void setFailureWeight(Double failureWeight) {
        this.failureWeight = failureWeight;
    }

    public Double getMediumThreshold() {
        return mediumThreshold;
    }

    public void setMediumThreshold(Double mediumThreshold) {
        this.mediumThreshold = mediumThreshold;
    }

    public Double getHighThreshold() {
        return highThreshold;
    }

    public void setHighThreshold(Double highThreshold) {
        this.highThreshold = highThreshold;
    }

    public Integer getUpcomingDays() {
        return upcomingDays;
    }

    public void setUpcomingDays(Integer upcomingDays) {
        this.upcomingDays = upcomingDays;
    }

    public Integer getUpcomingKm() {
        return upcomingKm;
    }

    public void setUpcomingKm(Integer upcomingKm) {
        this.upcomingKm = upcomingKm;
    }
}
