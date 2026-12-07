package com.grupone.maintenance.controller;

import com.grupone.maintenance.dto.VehicleRiskResponse;
import com.grupone.maintenance.model.Prediction;
import com.grupone.maintenance.model.PredictionSettings;
import com.grupone.maintenance.model.RiskLevel;
import com.grupone.maintenance.service.PredictionService;
import com.grupone.maintenance.service.PredictionSettingsService;
import com.grupone.maintenance.service.PredictiveJobs;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/v1/predictions")
public class PredictionController {

    private final PredictionService predictionService;
    private final PredictionSettingsService settingsService;
    private final PredictiveJobs predictiveJobs;

    public PredictionController(PredictionService predictionService,
                                PredictionSettingsService settingsService,
                                PredictiveJobs predictiveJobs) {
        this.predictionService = predictionService;
        this.settingsService = settingsService;
        this.predictiveJobs = predictiveJobs;
    }

    /** Predicciones por componente, ordenadas de mayor a menor riesgo. */
    @GetMapping
    public List<Prediction> getAll(@RequestParam(required = false) String vehicleId,
                                   @RequestParam(required = false) RiskLevel level) {
        return predictionService.findAll(vehicleId, level);
    }

    /** Riesgo resumido por vehiculo. */
    @GetMapping("/vehicles")
    public List<VehicleRiskResponse> vehicleRisks() {
        return predictionService.vehicleRisks();
    }

    /** Recalcula toda la flota y evalua las alertas automaticas. */
    @PostMapping("/recalculate")
    public Map<String, Object> recalculate() {
        int alerts = predictiveJobs.run();
        return Map.of("predictions", predictionService.findAll(null, null).size(), "alertsCreated", alerts);
    }

    @GetMapping("/settings")
    public PredictionSettings getSettings() {
        return settingsService.get();
    }

    @PutMapping("/settings")
    public PredictionSettings updateSettings(@Valid @RequestBody PredictionSettings settings) {
        PredictionSettings saved = settingsService.update(settings);
        predictiveJobs.run();
        return saved;
    }
}
