package com.grupone.maintenance.dto;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.PositiveOrZero;

import java.time.LocalDate;

/** Nueva lectura de odometro (HU-04). Si no se envia fecha se usa la del dia. */
public record MileageReadingRequest(
        LocalDate date,
        @NotNull @PositiveOrZero Long mileage
) {
}
