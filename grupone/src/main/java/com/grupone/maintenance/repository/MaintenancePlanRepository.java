package com.grupone.maintenance.repository;

import com.grupone.maintenance.model.MaintenancePlan;
import org.springframework.data.mongodb.repository.MongoRepository;

import java.util.List;
import java.util.Optional;

public interface MaintenancePlanRepository extends MongoRepository<MaintenancePlan, String> {
    Optional<MaintenancePlan> findByComponentIgnoreCase(String component);

    List<MaintenancePlan> findByActiveTrue();
}
