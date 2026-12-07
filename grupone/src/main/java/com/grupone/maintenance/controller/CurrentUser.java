package com.grupone.maintenance.controller;

import org.springframework.security.oauth2.jwt.Jwt;

/** Obtiene el nombre del usuario autenticado a partir del token de Keycloak. */
final class CurrentUser {

    private CurrentUser() {
    }

    static String username(Jwt jwt) {
        if (jwt == null) {
            return null;
        }
        String username = jwt.getClaimAsString("preferred_username");
        return username != null ? username : jwt.getSubject();
    }
}
