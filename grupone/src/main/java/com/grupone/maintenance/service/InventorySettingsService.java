package com.grupone.maintenance.service;

import com.grupone.maintenance.model.InventorySettings;
import com.grupone.maintenance.repository.InventorySettingsRepository;
import org.springframework.stereotype.Service;

@Service
public class InventorySettingsService {

    private final InventorySettingsRepository repository;

    public InventorySettingsService(InventorySettingsRepository repository) {
        this.repository = repository;
    }

    public InventorySettings get() {
        return repository.findById(InventorySettings.DEFAULT_ID).orElseGet(InventorySettings::new);
    }

    public InventorySettings update(InventorySettings settings) {
        settings.setId(InventorySettings.DEFAULT_ID);
        return repository.save(settings);
    }
}
