package com.grupone.maintenance.controller;

import com.grupone.maintenance.dto.ConsumptionAnalysis;
import com.grupone.maintenance.dto.PartPlanning;
import com.grupone.maintenance.model.InventorySettings;
import com.grupone.maintenance.service.InventoryPlanningService;
import com.grupone.maintenance.service.InventorySettingsService;
import com.grupone.maintenance.service.PartConsumptionService;
import jakarta.validation.Valid;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDate;
import java.util.List;

/** Planificacion de inventario: EOQ, punto de reorden, semaforo y analisis de consumo. */
@RestController
@RequestMapping("/api/v1/inventory")
public class InventoryController {

    private final InventoryPlanningService planningService;
    private final InventorySettingsService settingsService;
    private final PartConsumptionService consumptionService;

    public InventoryController(InventoryPlanningService planningService,
                               InventorySettingsService settingsService,
                               PartConsumptionService consumptionService) {
        this.planningService = planningService;
        this.settingsService = settingsService;
        this.consumptionService = consumptionService;
    }

    /** EOQ, punto de reorden y semaforo de cada repuesto (filtros opcionales). */
    @GetMapping("/planning")
    public List<PartPlanning> planning(@RequestParam(required = false) String status,
                                       @RequestParam(required = false) String category) {
        return planningService.planAll().stream()
                .filter(p -> status == null || status.isBlank() || status.equalsIgnoreCase(p.status()))
                .filter(p -> category == null || category.isBlank() || category.equalsIgnoreCase(p.category()))
                .toList();
    }

    @GetMapping("/planning/{sparePartId}")
    public PartPlanning planningOf(@PathVariable String sparePartId) {
        return planningService.plan(sparePartId);
    }

    @GetMapping("/settings")
    public InventorySettings getSettings() {
        return settingsService.get();
    }

    @PutMapping("/settings")
    public InventorySettings updateSettings(@Valid @RequestBody InventorySettings settings) {
        return settingsService.update(settings);
    }

    /** Repuestos que mas entran y salen en los vehiculos mas recurrentes, con rotacion y ABC. */
    @GetMapping("/consumption")
    public ConsumptionAnalysis consumption(
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
            @RequestParam(required = false) Integer top) {
        return consumptionService.analyze(from, to, top);
    }
}
