package com.grupone.maintenance.dto;

import java.time.LocalDate;

/**
 * Planificacion de reposicion de un repuesto con el modelo EOQ clasico
 * (reposicion instantanea) y su semaforo de inventario.
 *
 * @param status          RED (pedir ya), YELLOW (preparar pedido) o GREEN (stock suficiente)
 * @param annualDemand    D: demanda anual estimada (unidades/año)
 * @param dailyDemand     d: demanda promedio diaria (unidades/dia)
 * @param eoq             Q*: lote economico de pedido = raiz(2DS/H); nulo sin demanda o sin costo
 * @param reorderPoint    punto de reorden = d·L + SS (nunca menor que el stock minimo)
 * @param yellowLimit     hasta este stock el semaforo esta en amarillo (= ROP + d·L)
 */
public record PartPlanning(
        String sparePartId,
        String sku,
        String name,
        String category,
        String brand,
        int stock,
        int minStock,
        double unitCost,
        boolean hasDemand,
        int consumedUnits,
        int analysisDays,
        double annualDemand,
        double dailyDemand,
        double demandStdDev,
        int leadTimeDays,
        double orderCost,
        double holdingCost,
        Integer eoq,
        Double ordersPerYear,
        Double cycleDays,
        int safetyStock,
        int reorderPoint,
        int yellowLimit,
        Double coverageDays,
        Integer daysUntilReorder,
        LocalDate reorderDate,
        Double annualOrderingCost,
        Double annualHoldingCost,
        Double annualTotalCost,
        int suggestedOrder,
        String status,
        String statusLabel,
        String recommendation) {
}
