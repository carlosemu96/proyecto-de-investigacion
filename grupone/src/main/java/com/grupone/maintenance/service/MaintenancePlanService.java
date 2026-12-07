package com.grupone.maintenance.service;

import com.grupone.maintenance.exception.ResourceNotFoundException;
import com.grupone.maintenance.model.MaintenancePlan;
import com.grupone.maintenance.repository.MaintenancePlanRepository;
import org.springframework.stereotype.Service;

import java.util.Comparator;
import java.util.List;

/** Gestion de los planes de mantenimiento por componente (HU-08). */
@Service
public class MaintenancePlanService {

    private final MaintenancePlanRepository repository;
    private final PredictiveJobs predictiveJobs;

    public MaintenancePlanService(MaintenancePlanRepository repository, PredictiveJobs predictiveJobs) {
        this.repository = repository;
        this.predictiveJobs = predictiveJobs;
    }

    public List<MaintenancePlan> findAll() {
        return repository.findAll().stream()
                .sorted(Comparator.comparing(MaintenancePlan::getComponent, String.CASE_INSENSITIVE_ORDER))
                .toList();
    }

    public MaintenancePlan findById(String id) {
        return repository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Plan de mantenimiento no encontrado: " + id));
    }

    public MaintenancePlan create(MaintenancePlan plan) {
        plan.setComponent(plan.getComponent().trim());
        repository.findByComponentIgnoreCase(plan.getComponent()).ifPresent(existing -> {
            throw new IllegalArgumentException("Ya existe un plan para el componente: " + plan.getComponent());
        });
        plan.setId(null);
        MaintenancePlan saved = repository.save(plan);
        predictiveJobs.run();
        return saved;
    }

    public MaintenancePlan update(String id, MaintenancePlan updated) {
        MaintenancePlan existing = findById(id);
        String component = updated.getComponent().trim();
        repository.findByComponentIgnoreCase(component).ifPresent(conflict -> {
            if (!conflict.getId().equals(id)) {
                throw new IllegalArgumentException("Ya existe un plan para el componente: " + component);
            }
        });
        existing.setComponent(component);
        existing.setDescription(updated.getDescription());
        existing.setIntervalKm(updated.getIntervalKm());
        existing.setIntervalDays(updated.getIntervalDays());
        existing.setActive(updated.isActive());
        MaintenancePlan saved = repository.save(existing);
        predictiveJobs.run();
        return saved;
    }

    public void delete(String id) {
        repository.delete(findById(id));
        predictiveJobs.run();
    }
}
