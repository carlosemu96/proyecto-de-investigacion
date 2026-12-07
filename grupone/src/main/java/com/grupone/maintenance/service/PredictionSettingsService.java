package com.grupone.maintenance.service;

import com.grupone.maintenance.model.PredictionSettings;
import com.grupone.maintenance.repository.PredictionSettingsRepository;
import org.springframework.stereotype.Service;

@Service
public class PredictionSettingsService {

    private final PredictionSettingsRepository repository;

    public PredictionSettingsService(PredictionSettingsRepository repository) {
        this.repository = repository;
    }

    public PredictionSettings get() {
        return repository.findById(PredictionSettings.DEFAULT_ID)
                .orElseGet(PredictionSettings::new);
    }

    public PredictionSettings update(PredictionSettings settings) {
        if (settings.getMediumThreshold() >= settings.getHighThreshold()) {
            throw new IllegalArgumentException("El umbral de riesgo medio debe ser menor que el umbral de riesgo alto");
        }
        double weights = settings.getIntervalWeight() + settings.getFailureWeight();
        if (weights <= 0 || weights > 1.0001) {
            throw new IllegalArgumentException("La suma de los pesos w1 y w2 debe ser mayor que 0 y no superar 1");
        }
        settings.setId(PredictionSettings.DEFAULT_ID);
        return repository.save(settings);
    }

    public PredictionSettings ensureDefaults() {
        return repository.findById(PredictionSettings.DEFAULT_ID)
                .orElseGet(() -> repository.save(new PredictionSettings()));
    }
}
