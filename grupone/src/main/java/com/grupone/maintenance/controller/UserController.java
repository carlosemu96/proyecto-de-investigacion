package com.grupone.maintenance.controller;

import com.grupone.maintenance.dto.UserRequest;
import com.grupone.maintenance.dto.UserResponse;
import com.grupone.maintenance.service.KeycloakUserService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

/** Administracion de usuarios y roles en Keycloak (solo rol admin). */
@RestController
@RequestMapping("/api/v1/users")
public class UserController {

    private final KeycloakUserService userService;

    public UserController(KeycloakUserService userService) {
        this.userService = userService;
    }

    @GetMapping
    public List<UserResponse> getAll() {
        return userService.findAll();
    }

    @GetMapping("/status")
    public Map<String, Object> status() {
        return Map.of("configured", userService.isConfigured(), "roles", KeycloakUserService.APP_ROLES);
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public UserResponse create(@Valid @RequestBody UserRequest request) {
        return userService.create(request);
    }

    @PutMapping("/{id}")
    public UserResponse update(@PathVariable String id, @Valid @RequestBody UserRequest request) {
        return userService.update(id, request);
    }

    @PatchMapping("/{id}/enabled")
    public UserResponse setEnabled(@PathVariable String id, @RequestParam boolean enabled) {
        return userService.setEnabled(id, enabled);
    }
}
