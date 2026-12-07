package com.grupone.maintenance.dto;

import com.grupone.maintenance.model.MovementType;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Size;

import java.time.LocalDate;

/** Registro manual de un movimiento de inventario (compra, ajuste o devolucion a proveedor). */
public record StockMovementRequest(
        @NotNull MovementType type,
        @NotNull @Positive Integer quantity,
        @PositiveOrZero Double unitCost,
        LocalDate date,
        @Size(max = 80) String reference,
        @Size(max = 80) String supplier,
        @Size(max = 300) String notes
) {
}
