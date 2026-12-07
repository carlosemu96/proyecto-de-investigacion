package com.grupone.maintenance.repository;

import com.grupone.maintenance.model.InventorySettings;
import org.springframework.data.mongodb.repository.MongoRepository;

public interface InventorySettingsRepository extends MongoRepository<InventorySettings, String> {
}
