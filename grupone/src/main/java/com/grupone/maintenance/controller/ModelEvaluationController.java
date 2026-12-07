package com.grupone.maintenance.controller;

import com.grupone.maintenance.dto.ModelEvaluationResponse;
import com.grupone.maintenance.model.RiskLevel;
import com.grupone.maintenance.service.ModelEvaluationService;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDate;

/** Precision del modelo predictivo medida con el historial (backtesting). */
@RestController
@RequestMapping("/api/v1/model-evaluation")
public class ModelEvaluationController {

    private final ModelEvaluationService modelEvaluationService;

    public ModelEvaluationController(ModelEvaluationService modelEvaluationService) {
        this.modelEvaluationService = modelEvaluationService;
    }

    @GetMapping
    public ModelEvaluationResponse evaluate(
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
            @RequestParam(required = false) String vehicleId,
            @RequestParam(required = false) Integer leadDays,
            @RequestParam(required = false) Integer horizonDays,
            @RequestParam(required = false) RiskLevel threshold) {
        return modelEvaluationService.evaluate(
                new ModelEvaluationService.Options(from, to, vehicleId, leadDays, horizonDays, threshold));
    }
}
