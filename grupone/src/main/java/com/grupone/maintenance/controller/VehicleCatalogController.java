package com.grupone.maintenance.controller;

import com.grupone.maintenance.service.VehicleCatalogService;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/** Catalogo de marcas y modelos para el formulario de vehiculos. */
@RestController
@RequestMapping("/api/v1/vehicle-catalog")
public class VehicleCatalogController {

    private final VehicleCatalogService catalogService;

    public VehicleCatalogController(VehicleCatalogService catalogService) {
        this.catalogService = catalogService;
    }

    @GetMapping
    public List<VehicleCatalogService.CatalogBrand> getAll() {
        return catalogService.findAll();
    }

    @GetMapping("/models")
    public List<String> getModels(@RequestParam String brand) {
        return catalogService.modelsOf(brand);
    }
}
