package com.grupone.maintenance.repository;

import com.grupone.maintenance.model.Alert;
import com.grupone.maintenance.model.AlertStatus;
import org.springframework.data.mongodb.repository.MongoRepository;

import java.util.Collection;
import java.util.List;

public interface AlertRepository extends MongoRepository<Alert, String> {
    List<Alert> findByStatus(AlertStatus status);

    List<Alert> findByVehicleId(String vehicleId);

    boolean existsByDedupKeyAndStatusIn(String dedupKey, Collection<AlertStatus> statuses);

    long countByStatus(AlertStatus status);
}
