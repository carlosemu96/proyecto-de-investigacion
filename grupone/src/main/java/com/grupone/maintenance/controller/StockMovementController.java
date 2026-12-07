package com.grupone.maintenance.controller;

import com.grupone.maintenance.model.MovementType;
import com.grupone.maintenance.model.StockMovement;
import com.grupone.maintenance.service.StockMovementService;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDate;
import java.util.List;

/** Movimientos de inventario de todos los repuestos (consulta general del kardex). */
@RestController
@RequestMapping("/api/v1/stock-movements")
public class StockMovementController {

    private final StockMovementService stockMovementService;

    public StockMovementController(StockMovementService stockMovementService) {
        this.stockMovementService = stockMovementService;
    }

    @GetMapping
    public List<StockMovement> getAll(@RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
                                      @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
                                      @RequestParam(required = false) MovementType type,
                                      @RequestParam(required = false) String sparePartId,
                                      @RequestParam(required = false) String maintenanceRecordId) {
        if (maintenanceRecordId != null && !maintenanceRecordId.isBlank()) {
            return stockMovementService.findByMaintenanceRecord(maintenanceRecordId);
        }
        return stockMovementService.findAll(from, to, type, sparePartId);
    }
}
