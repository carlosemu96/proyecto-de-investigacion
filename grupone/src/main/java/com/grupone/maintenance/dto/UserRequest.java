package com.grupone.maintenance.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/**
 * Datos para crear o editar un usuario en Keycloak (HU-02).
 * La contrasena es obligatoria solo al crear.
 */
public record UserRequest(
        @NotBlank @Size(min = 3, max = 50) String username,
        @Email String email,
        String firstName,
        String lastName,
        @Size(min = 8, max = 64) String password,
        @NotBlank @Pattern(regexp = "admin|manager|mechanic|viewer") String role,
        Boolean enabled
) {
}
