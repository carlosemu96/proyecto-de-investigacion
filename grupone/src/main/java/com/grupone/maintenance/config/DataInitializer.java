package com.grupone.maintenance.config;

import com.grupone.maintenance.model.MaintenancePlan;
import com.grupone.maintenance.repository.MaintenancePlanRepository;
import com.grupone.maintenance.service.BrandService;
import com.grupone.maintenance.service.PredictionSettingsService;
import com.grupone.maintenance.service.SparePartService;
import com.grupone.maintenance.service.StockMovementService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.CommandLineRunner;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

import java.util.List;

/**
 * Carga los planes de mantenimiento por defecto (intervalos de referencia del
 * fabricante) y los parametros del modelo predictivo si aun no existen.
 */
@Component
@Order(1)
public class DataInitializer implements CommandLineRunner {

    private static final Logger log = LoggerFactory.getLogger(DataInitializer.class);

    private final MaintenancePlanRepository planRepository;
    private final PredictionSettingsService settingsService;
    private final BrandService brandService;
    private final SparePartService sparePartService;
    private final StockMovementService stockMovementService;

    public DataInitializer(MaintenancePlanRepository planRepository,
                           PredictionSettingsService settingsService,
                           BrandService brandService,
                           SparePartService sparePartService,
                           StockMovementService stockMovementService) {
        this.planRepository = planRepository;
        this.settingsService = settingsService;
        this.brandService = brandService;
        this.sparePartService = sparePartService;
        this.stockMovementService = stockMovementService;
    }

    @Override
    public void run(String... args) {
        try {
            settingsService.ensureDefaults();
            brandService.ensureDefaults();
            int normalized = sparePartService.normalizeExistingCategories();
            if (normalized > 0) {
                log.info("Categorias de repuestos estandarizadas: {}", normalized);
            }
            stockMovementService.ensureInitialBalances();
            if (planRepository.count() == 0) {
                planRepository.saveAll(List.of(
                        plan("Cambio de aceite y filtros", "Aceite de motor, filtro de aceite y revisión de fluidos", 5000, 180),
                        plan("Sistema de frenos", "Pastillas, discos y líquido de frenos", 20000, 365),
                        plan("Neumáticos", "Rotación, alineación y balanceo", 10000, 180),
                        plan("Sistema eléctrico", "Batería, alternador, luces y sensores", 20000, 365),
                        plan("Suspensión y dirección", "Amortiguadores, rótulas y terminales", 30000, 365),
                        plan("Correas y mangueras", "Correa de distribución, accesorios y mangueras", 40000, 730),
                        plan("Filtro de aire", "Filtro de aire de motor y de cabina", 15000, 365),
                        plan("Sistema de refrigeración", "Refrigerante, radiador y termostato", 40000, 730)));
                log.info("Planes de mantenimiento por defecto creados");
            }
        } catch (RuntimeException ex) {
            log.warn("No fue posible cargar los datos iniciales: {}", ex.getMessage());
        }
    }

    private static MaintenancePlan plan(String component, String description, int km, int days) {
        MaintenancePlan plan = new MaintenancePlan();
        plan.setComponent(component);
        plan.setDescription(description);
        plan.setIntervalKm(km);
        plan.setIntervalDays(days);
        plan.setActive(true);
        return plan;
    }
}
