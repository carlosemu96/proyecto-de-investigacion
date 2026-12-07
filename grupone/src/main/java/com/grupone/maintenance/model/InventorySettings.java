package com.grupone.maintenance.model;

import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.mapping.Document;

/**
 * Parametros del modelo de inventario EOQ clasico (lote economico con
 * reposicion instantanea) y del punto de reorden.
 */
@Document(collection = "inventory_settings")
public class InventorySettings {

    public static final String DEFAULT_ID = "default";

    @Id
    private String id = DEFAULT_ID;

    /** S: costo de emitir un pedido (transporte, gestion), en $ por pedido. */
    @NotNull
    @DecimalMin("0.01")
    private Double orderCost = 20.0;

    /** i: costo anual de mantener inventario como fraccion del costo unitario (0,25 = 25 %). */
    @NotNull
    @DecimalMin("0.01")
    @DecimalMax("1.0")
    private Double holdingRate = 0.25;

    /** L: tiempo de entrega del proveedor en dias (si el repuesto no define el suyo). */
    @NotNull
    @Min(0)
    @Max(180)
    private Integer defaultLeadTimeDays = 7;

    /** Nivel de servicio para el stock de seguridad (0,95 = 95 %). */
    @NotNull
    @DecimalMin("0.5")
    @DecimalMax("0.999")
    private Double serviceLevel = 0.95;

    /** Dias de historial usados para estimar la demanda. */
    @NotNull
    @Min(30)
    @Max(1095)
    private Integer analysisDays = 365;

    public String getId() {
        return id;
    }

    public void setId(String id) {
        this.id = id;
    }

    public Double getOrderCost() {
        return orderCost;
    }

    public void setOrderCost(Double orderCost) {
        this.orderCost = orderCost;
    }

    public Double getHoldingRate() {
        return holdingRate;
    }

    public void setHoldingRate(Double holdingRate) {
        this.holdingRate = holdingRate;
    }

    public Integer getDefaultLeadTimeDays() {
        return defaultLeadTimeDays;
    }

    public void setDefaultLeadTimeDays(Integer defaultLeadTimeDays) {
        this.defaultLeadTimeDays = defaultLeadTimeDays;
    }

    public Double getServiceLevel() {
        return serviceLevel;
    }

    public void setServiceLevel(Double serviceLevel) {
        this.serviceLevel = serviceLevel;
    }

    public Integer getAnalysisDays() {
        return analysisDays;
    }

    public void setAnalysisDays(Integer analysisDays) {
        this.analysisDays = analysisDays;
    }
}
