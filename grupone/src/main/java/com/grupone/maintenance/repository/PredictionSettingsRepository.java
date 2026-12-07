package com.grupone.maintenance.repository;

import com.grupone.maintenance.model.PredictionSettings;
import org.springframework.data.mongodb.repository.MongoRepository;

public interface PredictionSettingsRepository extends MongoRepository<PredictionSettings, String> {
}
