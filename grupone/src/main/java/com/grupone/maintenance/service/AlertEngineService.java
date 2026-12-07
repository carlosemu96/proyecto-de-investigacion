package com.grupone.maintenance.service;

import com.grupone.maintenance.dto.PartPlanning;
import com.grupone.maintenance.model.Alert;
import com.grupone.maintenance.model.AlertStatus;
import com.grupone.maintenance.model.AlertType;
import com.grupone.maintenance.model.MaintenanceRecord;
import com.grupone.maintenance.model.Prediction;
import com.grupone.maintenance.model.PredictionSettings;
import com.grupone.maintenance.model.RiskLevel;
import com.grupone.maintenance.model.Vehicle;
import com.grupone.maintenance.repository.AlertRepository;
import com.grupone.maintenance.repository.MaintenanceRecordRepository;
import com.grupone.maintenance.repository.PredictionRepository;
import com.grupone.maintenance.repository.SparePartRepository;
import com.grupone.maintenance.repository.VehicleRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * Generacion automatica de alertas (HU-11): mantenimiento proximo, mantenimiento
 * vencido, riesgo alto y stock minimo. Usa una clave de deduplicacion para no
 * repetir una alerta mientras la anterior siga abierta o reconocida.
 */
@Service
public class AlertEngineService {

    private static final Logger log = LoggerFactory.getLogger(AlertEngineService.class);
    private static final List<AlertStatus> ACTIVE_STATUSES = List.of(AlertStatus.OPEN, AlertStatus.ACKNOWLEDGED);

    private final AlertRepository alertRepository;
    private final PredictionRepository predictionRepository;
    private final SparePartRepository sparePartRepository;
    private final MaintenanceRecordRepository maintenanceRecordRepository;
    private final VehicleRepository vehicleRepository;
    private final PredictionSettingsService settingsService;
    private final InventoryPlanningService inventoryPlanningService;
    private final Clock clock;

    public AlertEngineService(AlertRepository alertRepository,
                              PredictionRepository predictionRepository,
                              SparePartRepository sparePartRepository,
                              MaintenanceRecordRepository maintenanceRecordRepository,
                              VehicleRepository vehicleRepository,
                              PredictionSettingsService settingsService,
                              InventoryPlanningService inventoryPlanningService,
                              Clock clock) {
        this.alertRepository = alertRepository;
        this.predictionRepository = predictionRepository;
        this.sparePartRepository = sparePartRepository;
        this.maintenanceRecordRepository = maintenanceRecordRepository;
        this.vehicleRepository = vehicleRepository;
        this.settingsService = settingsService;
        this.inventoryPlanningService = inventoryPlanningService;
        this.clock = clock;
    }

    /** Evalua todas las reglas y devuelve la cantidad de alertas nuevas creadas. */
    public int evaluateAll() {
        PredictionSettings settings = settingsService.get();
        LocalDate today = LocalDate.now(clock);
        int created = 0;

        List<Prediction> predictions = predictionRepository.findAll();
        for (Prediction p : predictions) {
            String who = p.getVehicleLabel() + " (" + p.getPlate() + ")";
            boolean overdue = p.getDaysRemaining() < 0 || p.getKmRemaining() < 0;
            boolean upcoming = !overdue && (p.getDaysRemaining() <= settings.getUpcomingDays()
                    || p.getKmRemaining() <= settings.getUpcomingKm());
            if (overdue) {
                created += create("OVERDUE:" + p.getVehicleId() + ":" + p.getComponent(), AlertType.OVERDUE_MAINTENANCE,
                        "HIGH", "Mantenimiento vencido: " + p.getComponent(),
                        who + " superó el intervalo de " + p.getComponent() + " (objetivo "
                                + p.getTargetKm() + " km; actual " + p.getCurrentKm() + " km).",
                        p.getVehicleId(), null, null);
            } else if (upcoming) {
                created += create("UPCOMING:" + p.getVehicleId() + ":" + p.getComponent(), AlertType.UPCOMING_MAINTENANCE,
                        "MEDIUM", "Mantenimiento próximo: " + p.getComponent(),
                        who + " requiere " + p.getComponent() + " en " + p.getDaysRemaining()
                                + " días o " + p.getKmRemaining() + " km (fecha estimada " + p.getEstimatedDate() + ").",
                        p.getVehicleId(), null, null);
            }
        }

        Map<String, Prediction> worstByVehicle = predictions.stream()
                .collect(Collectors.toMap(Prediction::getVehicleId, Function.identity(),
                        (a, b) -> a.getRiskIndex() >= b.getRiskIndex() ? a : b));
        for (Prediction worst : worstByVehicle.values()) {
            if (worst.getRiskLevel() == RiskLevel.HIGH) {
                created += create("HIGH_RISK:" + worst.getVehicleId(), AlertType.HIGH_RISK, "CRITICAL",
                        "Riesgo alto de falla: " + worst.getPlate(),
                        worst.getVehicleLabel() + " (" + worst.getPlate() + ") tiene un índice de riesgo de "
                                + worst.getRiskIndex() + ". Componente crítico: " + worst.getComponent() + ".",
                        worst.getVehicleId(), null, null);
            }
        }

        // Semaforo de inventario: alerta cuando el repuesto entra en zona roja (punto de reorden EOQ).
        for (PartPlanning plan : inventoryPlanningService.planAll()) {
            if (InventoryPlanningService.RED.equals(plan.status())) {
                created += create("LOW_STOCK:" + plan.sparePartId(), AlertType.LOW_STOCK,
                        plan.stock() == 0 ? "HIGH" : "MEDIUM",
                        "Reponer repuesto: " + plan.name(),
                        plan.name() + " (" + plan.sku() + ") tiene " + plan.stock()
                                + " unidades; punto de reorden " + plan.reorderPoint() + " u. Pedido sugerido: "
                                + plan.suggestedOrder() + " u." + (plan.eoq() != null ? " (lote económico EOQ)." : "."),
                        null, null, plan.sparePartId());
            }
        }

        Map<String, Vehicle> vehicles = vehicleRepository.findAll().stream()
                .collect(Collectors.toMap(Vehicle::getId, Function.identity()));
        for (MaintenanceRecord record : maintenanceRecordRepository.findAll()) {
            boolean pending = MaintenanceRecords.PLANNED.equalsIgnoreCase(record.getStatus())
                    || MaintenanceRecords.OVERDUE.equalsIgnoreCase(record.getStatus());
            if (pending && record.getPlannedDate() != null && record.getPlannedDate().isBefore(today)) {
                Vehicle v = vehicles.get(record.getVehicleId());
                String who = v != null ? v.getBrand() + " " + v.getModel() + " (" + v.getPlate() + ")" : "Vehículo " + record.getVehicleId();
                created += create("OVERDUE_RECORD:" + record.getId(), AlertType.OVERDUE_MAINTENANCE, "HIGH",
                        "Orden de mantenimiento vencida",
                        who + " tiene una orden planificada para " + record.getPlannedDate() + " sin completar.",
                        record.getVehicleId(), record.getId(), null);
            }
        }

        if (created > 0) {
            log.info("Alertas automaticas creadas: {}", created);
        }
        return created;
    }

    private int create(String dedupKey, AlertType type, String severity, String title, String message,
                       String vehicleId, String maintenanceRecordId, String sparePartId) {
        if (alertRepository.existsByDedupKeyAndStatusIn(dedupKey, ACTIVE_STATUSES)) {
            return 0;
        }
        Alert alert = new Alert();
        alert.setDedupKey(dedupKey);
        alert.setType(type);
        alert.setSeverity(severity);
        alert.setTitle(title);
        alert.setMessage(message);
        alert.setVehicleId(vehicleId);
        alert.setMaintenanceRecordId(maintenanceRecordId);
        alert.setSparePartId(sparePartId);
        alert.setStatus(AlertStatus.OPEN);
        alert.setCreatedAt(Instant.now(clock));
        alertRepository.save(alert);
        return 1;
    }

    /** Alertas abiertas ordenadas de la mas reciente a la mas antigua. */
    public List<Alert> openAlerts() {
        return alertRepository.findByStatus(AlertStatus.OPEN).stream()
                .sorted(Comparator.comparing(Alert::getCreatedAt, Comparator.nullsLast(Comparator.reverseOrder())))
                .toList();
    }
}
