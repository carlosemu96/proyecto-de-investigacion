package com.grupone.maintenance.controller;

import com.grupone.maintenance.model.MaintenancePlan;
import com.grupone.maintenance.service.MaintenancePlanService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/v1/maintenance-plans")
public class MaintenancePlanController {

    private final MaintenancePlanService service;

    public MaintenancePlanController(MaintenancePlanService service) {
        this.service = service;
    }

    @GetMapping
    public List<MaintenancePlan> getAll() {
        return service.findAll();
    }

    @GetMapping("/{id}")
    public MaintenancePlan getById(@PathVariable String id) {
        return service.findById(id);
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public MaintenancePlan create(@Valid @RequestBody MaintenancePlan plan) {
        return service.create(plan);
    }

    @PutMapping("/{id}")
    public MaintenancePlan update(@PathVariable String id, @Valid @RequestBody MaintenancePlan plan) {
        return service.update(id, plan);
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(@PathVariable String id) {
        service.delete(id);
    }
}
