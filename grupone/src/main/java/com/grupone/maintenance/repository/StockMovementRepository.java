package com.grupone.maintenance.repository;

import com.grupone.maintenance.model.StockMovement;
import org.springframework.data.mongodb.repository.MongoRepository;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface StockMovementRepository extends MongoRepository<StockMovement, String> {
    List<StockMovement> findBySparePartIdOrderByCreatedAtAsc(String sparePartId);

    Optional<StockMovement> findFirstBySparePartIdOrderByCreatedAtDesc(String sparePartId);

    boolean existsBySparePartId(String sparePartId);

    List<StockMovement> findByMaintenanceRecordId(String maintenanceRecordId);

    void deleteBySparePartIdIn(Collection<String> sparePartIds);
}
