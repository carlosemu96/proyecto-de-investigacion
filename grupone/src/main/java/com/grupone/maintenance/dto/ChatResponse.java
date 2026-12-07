package com.grupone.maintenance.dto;

/** Respuesta del asistente. configured=false cuando no hay clave de API definida. */
public record ChatResponse(
        String reply,
        String model,
        boolean configured
) {
}
