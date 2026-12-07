package com.grupone.maintenance.controller;

import com.grupone.maintenance.service.DemoDataService;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

/** Carga y eliminacion de los datos de prueba (solo administradores). */
@RestController
@RequestMapping("/api/v1/demo-data")
public class DemoDataController {

    private final DemoDataService demoDataService;

    public DemoDataController(DemoDataService demoDataService) {
        this.demoDataService = demoDataService;
    }

    @GetMapping
    public Map<String, Object> status() {
        return demoDataService.status();
    }

    /** Genera (o regenera) los 12 vehiculos y 8 repuestos DEMO- con 18 meses de historia. */
    @PostMapping
    public Map<String, Object> load() {
        return demoDataService.load();
    }

    /** Elimina solo los registros con prefijo DEMO-; los datos reales no se tocan. */
    @DeleteMapping
    public Map<String, Object> remove() {
        return demoDataService.removeDemoData();
    }
}
