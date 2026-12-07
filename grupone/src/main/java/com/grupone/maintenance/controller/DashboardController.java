package com.grupone.maintenance.controller;

import com.grupone.maintenance.dto.DashboardSummaryResponse;
import com.grupone.maintenance.dto.KpiResponse;
import com.grupone.maintenance.service.DashboardService;
import com.grupone.maintenance.service.KpiService;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.web.bind.annotation.RequestParam;

import java.time.LocalDate;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/dashboard")
public class DashboardController {

    private final DashboardService dashboardService;
    private final KpiService kpiService;

    public DashboardController(DashboardService dashboardService, KpiService kpiService) {
        this.dashboardService = dashboardService;
        this.kpiService = kpiService;
    }

    @GetMapping("/summary")
    public DashboardSummaryResponse summary() {
        return dashboardService.summary();
    }

    /** Indicadores clave (disponibilidad, MTBF, MTTR, % planificado, frecuencia de fallas) por periodo. */
    @GetMapping("/kpis")
    public KpiResponse kpis(@RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
                            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to) {
        return kpiService.compute(from, to);
    }
}
