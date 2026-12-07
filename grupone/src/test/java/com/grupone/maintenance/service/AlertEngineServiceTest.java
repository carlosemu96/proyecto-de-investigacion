package com.grupone.maintenance.service;

import com.grupone.maintenance.model.Alert;
import com.grupone.maintenance.model.AlertType;
import com.grupone.maintenance.model.Prediction;
import com.grupone.maintenance.model.InventorySettings;
import com.grupone.maintenance.model.PredictionSettings;
import com.grupone.maintenance.model.RiskLevel;
import com.grupone.maintenance.model.SparePart;
import com.grupone.maintenance.repository.AlertRepository;
import com.grupone.maintenance.repository.MaintenanceRecordRepository;
import com.grupone.maintenance.repository.PredictionRepository;
import com.grupone.maintenance.repository.SparePartRepository;
import com.grupone.maintenance.repository.StockMovementRepository;
import com.grupone.maintenance.repository.VehicleRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.time.Clock;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.atLeastOnce;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** PU-08: generacion de alertas por riesgo alto y stock minimo, sin duplicados. */
class AlertEngineServiceTest {

    private static final LocalDate TODAY = LocalDate.of(2026, 6, 30);

    private final AlertRepository alertRepository = mock(AlertRepository.class);
    private final PredictionRepository predictionRepository = mock(PredictionRepository.class);
    private final SparePartRepository sparePartRepository = mock(SparePartRepository.class);
    private final MaintenanceRecordRepository recordRepository = mock(MaintenanceRecordRepository.class);
    private final VehicleRepository vehicleRepository = mock(VehicleRepository.class);
    private final PredictionSettingsService settingsService = mock(PredictionSettingsService.class);
    private final Clock clock = Clock.fixed(TODAY.atStartOfDay(ZoneId.systemDefault()).toInstant(), ZoneId.systemDefault());
    private final InventorySettingsService inventorySettings = mock(InventorySettingsService.class);
    private final InventoryPlanningService planning = new InventoryPlanningService(sparePartRepository,
            mock(StockMovementRepository.class), inventorySettings, clock);
    private final AlertEngineService engine = new AlertEngineService(alertRepository, predictionRepository,
            sparePartRepository, recordRepository, vehicleRepository, settingsService, planning, clock);

    @BeforeEach
    void setUp() {
        when(settingsService.get()).thenReturn(new PredictionSettings());
        when(inventorySettings.get()).thenReturn(new InventorySettings());
        when(recordRepository.findAll()).thenReturn(List.of());
        when(vehicleRepository.findAll()).thenReturn(List.of());
    }

    @Test
    void createsCriticalAlertForHighRiskAndOverdueComponent() {
        when(predictionRepository.findAll()).thenReturn(List.of(prediction(-5L, -200L, 0.92, RiskLevel.HIGH)));
        when(sparePartRepository.findAll()).thenReturn(List.of());

        int created = engine.evaluateAll();

        assertThat(created).isEqualTo(2);
        ArgumentCaptor<Alert> captor = ArgumentCaptor.forClass(Alert.class);
        verify(alertRepository, atLeastOnce()).save(captor.capture());
        assertThat(captor.getAllValues()).extracting(Alert::getType)
                .containsExactlyInAnyOrder(AlertType.OVERDUE_MAINTENANCE, AlertType.HIGH_RISK);
        assertThat(captor.getAllValues()).extracting(Alert::getSeverity).contains("CRITICAL");
    }

    @Test
    void createsLowStockAlertAndSkipsDuplicates() {
        when(predictionRepository.findAll()).thenReturn(List.of());
        SparePart part = new SparePart();
        part.setId("p1");
        part.setSku("BRK-001");
        part.setName("Pastillas de freno");
        part.setStock(1);
        part.setMinStock(4);
        part.setUnitCost(45.0);
        when(sparePartRepository.findAll()).thenReturn(List.of(part));

        assertThat(engine.evaluateAll()).isEqualTo(1);

        when(alertRepository.existsByDedupKeyAndStatusIn(eq("LOW_STOCK:p1"), anyCollection())).thenReturn(true);
        assertThat(engine.evaluateAll()).isZero();
    }

    @Test
    void lowRiskWithTimeLeftCreatesNoAlerts() {
        when(predictionRepository.findAll()).thenReturn(List.of(prediction(60L, 3000L, 0.3, RiskLevel.LOW)));
        when(sparePartRepository.findAll()).thenReturn(List.of());

        assertThat(engine.evaluateAll()).isZero();
        verify(alertRepository, never()).save(any());
    }

    private static Prediction prediction(long days, long km, double risk, RiskLevel level) {
        Prediction p = new Prediction();
        p.setVehicleId("v1");
        p.setPlate("AB123CD");
        p.setVehicleLabel("Toyota Hilux");
        p.setComponent("Sistema de frenos");
        p.setDaysRemaining(days);
        p.setKmRemaining(km);
        p.setTargetKm(40_000L);
        p.setCurrentKm(40_000L - km);
        p.setEstimatedDate(TODAY.plusDays(days));
        p.setRiskIndex(risk);
        p.setRiskLevel(level);
        return p;
    }
}
