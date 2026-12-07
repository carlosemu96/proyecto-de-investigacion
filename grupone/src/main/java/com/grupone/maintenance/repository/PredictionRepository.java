package com.grupone.maintenance.repository;

import com.grupone.maintenance.model.Prediction;
import com.grupone.maintenance.model.RiskLevel;
import org.springframework.data.mongodb.repository.MongoRepository;

import java.util.List;

public interface PredictionRepository extends MongoRepository<Prediction, String> {
    List<Prediction> findByVehicleId(String vehicleId);

    List<Prediction> findByRiskLevel(RiskLevel riskLevel);

    void deleteByVehicleId(String vehicleId);
}
