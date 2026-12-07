package com.grupone.maintenance.service;

import com.grupone.maintenance.dto.UserRequest;
import com.grupone.maintenance.dto.UserResponse;
import com.grupone.maintenance.exception.ExternalServiceException;
import com.grupone.maintenance.exception.ServiceUnavailableException;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Service;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.util.MultiValueMap;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestClientResponseException;

import java.net.URI;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Gestion de usuarios y roles (HU-02) a traves de la API de administracion de
 * Keycloak, usando la cuenta de servicio del cliente maintenance-backend.
 */
@Service
public class KeycloakUserService {

    /** Roles de la aplicacion ordenados de mayor a menor privilegio. */
    public static final List<String> APP_ROLES = List.of("admin", "manager", "mechanic", "viewer");

    private static final ParameterizedTypeReference<List<Map<String, Object>>> LIST_OF_MAPS =
            new ParameterizedTypeReference<>() {
            };
    private static final ParameterizedTypeReference<Map<String, Object>> MAP =
            new ParameterizedTypeReference<>() {
            };

    private final RestClient restClient;
    private final String serverUrl;
    private final String realm;
    private final String clientId;
    private final String clientSecret;

    public KeycloakUserService(RestClient.Builder builder,
                               @Value("${app.keycloak.admin.server-url}") String serverUrl,
                               @Value("${app.keycloak.admin.realm}") String realm,
                               @Value("${app.keycloak.admin.client-id}") String clientId,
                               @Value("${app.keycloak.admin.client-secret:}") String clientSecret) {
        this.restClient = builder.build();
        this.serverUrl = serverUrl.endsWith("/") ? serverUrl.substring(0, serverUrl.length() - 1) : serverUrl;
        this.realm = realm;
        this.clientId = clientId;
        this.clientSecret = clientSecret;
    }

    public boolean isConfigured() {
        return clientSecret != null && !clientSecret.isBlank();
    }

    public List<UserResponse> findAll() {
        String token = token();
        List<Map<String, Object>> users = call(() -> restClient.get()
                .uri(adminUrl("/users?max=500&briefRepresentation=false"))
                .headers(h -> h.setBearerAuth(token))
                .retrieve()
                .body(LIST_OF_MAPS));
        List<UserResponse> result = new ArrayList<>();
        if (users != null) {
            for (Map<String, Object> user : users) {
                String username = string(user.get("username"));
                if (username.startsWith("service-account-")) {
                    continue;
                }
                result.add(toResponse(user, primaryRole(token, string(user.get("id")))));
            }
        }
        return result;
    }

    public UserResponse create(UserRequest request) {
        if (request.password() == null || request.password().isBlank()) {
            throw new IllegalArgumentException("La contraseña es obligatoria (mínimo 8 caracteres)");
        }
        String token = token();
        Map<String, Object> body = new HashMap<>();
        body.put("username", request.username().trim());
        body.put("email", request.email());
        body.put("firstName", request.firstName());
        body.put("lastName", request.lastName());
        body.put("enabled", request.enabled() == null || request.enabled());
        body.put("emailVerified", true);
        body.put("credentials", List.of(Map.of("type", "password", "value", request.password(), "temporary", false)));

        ResponseEntity<Void> response = call(() -> restClient.post()
                .uri(adminUrl("/users"))
                .headers(h -> h.setBearerAuth(token))
                .contentType(MediaType.APPLICATION_JSON)
                .body(body)
                .retrieve()
                .toBodilessEntity());
        URI location = response.getHeaders().getLocation();
        if (location == null) {
            throw new ExternalServiceException("Keycloak no devolvió el identificador del usuario creado");
        }
        String path = location.getPath();
        String id = path.substring(path.lastIndexOf('/') + 1);
        setRole(token, id, request.role());
        return findById(token, id);
    }

    public UserResponse update(String id, UserRequest request) {
        String token = token();
        Map<String, Object> body = new HashMap<>();
        body.put("email", request.email());
        body.put("firstName", request.firstName());
        body.put("lastName", request.lastName());
        if (request.enabled() != null) {
            body.put("enabled", request.enabled());
        }
        call(() -> restClient.put()
                .uri(adminUrl("/users/" + id))
                .headers(h -> h.setBearerAuth(token))
                .contentType(MediaType.APPLICATION_JSON)
                .body(body)
                .retrieve()
                .toBodilessEntity());
        setRole(token, id, request.role());
        if (request.password() != null && !request.password().isBlank()) {
            resetPassword(token, id, request.password());
        }
        return findById(token, id);
    }

    public UserResponse setEnabled(String id, boolean enabled) {
        String token = token();
        call(() -> restClient.put()
                .uri(adminUrl("/users/" + id))
                .headers(h -> h.setBearerAuth(token))
                .contentType(MediaType.APPLICATION_JSON)
                .body(Map.of("enabled", enabled))
                .retrieve()
                .toBodilessEntity());
        return findById(token, id);
    }

    private UserResponse findById(String token, String id) {
        Map<String, Object> user = call(() -> restClient.get()
                .uri(adminUrl("/users/" + id))
                .headers(h -> h.setBearerAuth(token))
                .retrieve()
                .body(MAP));
        return toResponse(user, primaryRole(token, id));
    }

    private void resetPassword(String token, String id, String password) {
        call(() -> restClient.put()
                .uri(adminUrl("/users/" + id + "/reset-password"))
                .headers(h -> h.setBearerAuth(token))
                .contentType(MediaType.APPLICATION_JSON)
                .body(Map.of("type", "password", "value", password, "temporary", false))
                .retrieve()
                .toBodilessEntity());
    }

    /** Deja al usuario con un unico rol de aplicacion. */
    private void setRole(String token, String userId, String role) {
        if (!APP_ROLES.contains(role)) {
            throw new IllegalArgumentException("Rol no válido: " + role);
        }
        List<Map<String, Object>> current = realmRoles(token, userId);
        List<Map<String, Object>> toRemove = current.stream()
                .filter(r -> APP_ROLES.contains(string(r.get("name"))) && !role.equals(string(r.get("name"))))
                .toList();
        if (!toRemove.isEmpty()) {
            call(() -> restClient.method(org.springframework.http.HttpMethod.DELETE)
                    .uri(adminUrl("/users/" + userId + "/role-mappings/realm"))
                    .headers(h -> h.setBearerAuth(token))
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(toRemove)
                    .retrieve()
                    .toBodilessEntity());
        }
        boolean hasRole = current.stream().anyMatch(r -> role.equals(string(r.get("name"))));
        if (!hasRole) {
            Map<String, Object> roleRepresentation = call(() -> restClient.get()
                    .uri(adminUrl("/roles/" + role))
                    .headers(h -> h.setBearerAuth(token))
                    .retrieve()
                    .body(MAP));
            call(() -> restClient.post()
                    .uri(adminUrl("/users/" + userId + "/role-mappings/realm"))
                    .headers(h -> h.setBearerAuth(token))
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(List.of(roleRepresentation))
                    .retrieve()
                    .toBodilessEntity());
        }
    }

    private String primaryRole(String token, String userId) {
        List<String> names = realmRoles(token, userId).stream().map(r -> string(r.get("name"))).toList();
        return APP_ROLES.stream().filter(names::contains).findFirst().orElse("");
    }

    private List<Map<String, Object>> realmRoles(String token, String userId) {
        List<Map<String, Object>> roles = call(() -> restClient.get()
                .uri(adminUrl("/users/" + userId + "/role-mappings/realm"))
                .headers(h -> h.setBearerAuth(token))
                .retrieve()
                .body(LIST_OF_MAPS));
        return roles != null ? roles : List.of();
    }

    private String token() {
        if (!isConfigured()) {
            throw new ServiceUnavailableException("La gestión de usuarios no está configurada: defina KEYCLOAK_ADMIN_CLIENT_SECRET "
                    + "y habilite la cuenta de servicio del cliente " + clientId + " en Keycloak.");
        }
        MultiValueMap<String, String> form = new LinkedMultiValueMap<>();
        form.add("grant_type", "client_credentials");
        form.add("client_id", clientId);
        form.add("client_secret", clientSecret);
        Map<String, Object> response = call(() -> restClient.post()
                .uri(serverUrl + "/realms/" + realm + "/protocol/openid-connect/token")
                .contentType(MediaType.APPLICATION_FORM_URLENCODED)
                .body(form)
                .retrieve()
                .body(MAP));
        if (response == null || response.get("access_token") == null) {
            throw new ExternalServiceException("Keycloak no devolvió un token de acceso");
        }
        return string(response.get("access_token"));
    }

    private String adminUrl(String path) {
        return serverUrl + "/admin/realms/" + realm + path;
    }

    private static UserResponse toResponse(Map<String, Object> user, String role) {
        return new UserResponse(
                string(user.get("id")),
                string(user.get("username")),
                string(user.get("email")),
                string(user.get("firstName")),
                string(user.get("lastName")),
                Boolean.TRUE.equals(user.get("enabled")),
                role);
    }

    private static String string(Object value) {
        return value != null ? value.toString() : "";
    }

    private <T> T call(java.util.function.Supplier<T> request) {
        try {
            return request.get();
        } catch (RestClientResponseException ex) {
            if (ex.getStatusCode().value() == 409) {
                throw new IllegalArgumentException("Ya existe un usuario con ese nombre de usuario o correo");
            }
            if (ex.getStatusCode().value() == 401 || ex.getStatusCode().value() == 403) {
                throw new ExternalServiceException("Keycloak rechazó la operación: revise el secreto y los roles "
                        + "(manage-users, view-users) de la cuenta de servicio");
            }
            throw new ExternalServiceException("Error de Keycloak (" + ex.getStatusCode().value() + ")", ex);
        } catch (RestClientException ex) {
            throw new ExternalServiceException("No fue posible conectar con Keycloak", ex);
        }
    }
}
