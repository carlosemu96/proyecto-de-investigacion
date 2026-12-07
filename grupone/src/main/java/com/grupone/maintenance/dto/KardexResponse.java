package com.grupone.maintenance.dto;

import com.grupone.maintenance.model.SparePart;
import com.grupone.maintenance.model.StockMovement;

import java.time.LocalDate;
import java.util.List;

/** Kardex valorizado de un repuesto en un periodo. */
public record KardexResponse(
        SparePart part,
        LocalDate from,
        LocalDate to,
        int openingQuantity,
        double openingValue,
        int totalIn,
        int totalOut,
        double totalInValue,
        double totalOutValue,
        int closingQuantity,
        double closingAverageCost,
        double closingValue,
        List<StockMovement> movements
) {
}
