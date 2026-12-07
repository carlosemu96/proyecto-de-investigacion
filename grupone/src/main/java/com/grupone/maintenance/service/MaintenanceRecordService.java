package com.grupone.maintenance.service;

import com.grupone.maintenance.exception.ResourceNotFoundException;
import com.grupone.maintenance.model.MaintenanceRecord;
import com.grupone.maintenance.model.MovementType;
import com.grupone.maintenance.model.SparePart;
import com.grupone.maintenance.model.UsedPart;
import com.grupone.maintenance.repository.MaintenanceRecordRepository;
import com.grupone.maintenance.repository.VehicleRepository;
import org.springframework.stereotype.Service;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * Ordenes de mantenimiento (HU-05). Al cerrar una orden (estado COMPLETED) se
 * descuentan los repuestos del inventario, se actualiza el kilometraje del
 * vehiculo y se recalculan las predicciones y alertas.
 */
@Service
public class MaintenanceRecordService {

    private final MaintenanceRecordRepository maintenanceRecordRepository;
    private final VehicleRepository vehicleRepository;
    private final SparePartService sparePartService;
    private final VehicleService vehicleService;
    private final PredictiveJobs predictiveJobs;
    private final StockMovementService stockMovementService;
    private final Clock clock;

    public MaintenanceRecordService(MaintenanceRecordRepository maintenanceRecordRepository,
                                    VehicleRepository vehicleRepository,
                                    SparePartService sparePartService,
                                    VehicleService vehicleService,
                                    PredictiveJobs predictiveJobs,
                                    StockMovementService stockMovementService,
                                    Clock clock) {
        this.maintenanceRecordRepository = maintenanceRecordRepository;
        this.vehicleRepository = vehicleRepository;
        this.sparePartService = sparePartService;
        this.vehicleService = vehicleService;
        this.predictiveJobs = predictiveJobs;
        this.stockMovementService = stockMovementService;
        this.clock = clock;
    }

    public List<MaintenanceRecord> findAll() {
        return maintenanceRecordRepository.findAll();
    }

    public List<MaintenanceRecord> findByVehicleId(String vehicleId) {
        return maintenanceRecordRepository.findByVehicleId(vehicleId).stream()
                .sorted(Comparator.comparing(MaintenanceRecords::eventDate,
                        Comparator.nullsLast(Comparator.reverseOrder())))
                .toList();
    }

    public List<MaintenanceRecord> findOverdue() {
        return maintenanceRecordRepository.findByPlannedDateBeforeAndStatus(LocalDate.now(clock), "PLANNED");
    }

    public MaintenanceRecord findById(String id) {
        return maintenanceRecordRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Maintenance record not found: " + id));
    }

    public MaintenanceRecord create(MaintenanceRecord record) {
        return create(record, null);
    }

    public MaintenanceRecord create(MaintenanceRecord record, String username) {
        vehicleRepository.findById(record.getVehicleId())
                .orElseThrow(() -> new IllegalArgumentException("Vehicle does not exist: " + record.getVehicleId()));
        record.setId(null);
        record.setCreatedAt(Instant.now(clock));
        record.setInventoryApplied(false);
        normalize(record);
        boolean consume = closeIfCompleted(record);
        MaintenanceRecord saved = maintenanceRecordRepository.save(record);
        if (consume) {
            consumeInventory(saved, username);
        }
        afterChange(saved, username);
        return saved;
    }

    public MaintenanceRecord update(String id, MaintenanceRecord updated) {
        return update(id, updated, null);
    }

    public MaintenanceRecord update(String id, MaintenanceRecord updated, String username) {
        MaintenanceRecord existing = findById(id);
        vehicleRepository.findById(updated.getVehicleId())
                .orElseThrow(() -> new IllegalArgumentException("Vehicle does not exist: " + updated.getVehicleId()));

        existing.setVehicleId(updated.getVehicleId());
        existing.setType(updated.getType());
        existing.setPlannedDate(updated.getPlannedDate());
        existing.setCompletedDate(updated.getCompletedDate());
        existing.setMileageAtService(updated.getMileageAtService());
        existing.setTotalCost(updated.getTotalCost());
        existing.setStatus(updated.getStatus());
        existing.setNotes(updated.getNotes());
        existing.setComponents(updated.getComponents());
        existing.setMechanic(updated.getMechanic());
        existing.setFailureDescription(updated.getFailureDescription());
        if (!Boolean.TRUE.equals(existing.getInventoryApplied())) {
            // Una vez descontado el inventario los repuestos de la orden no se modifican.
            existing.setParts(updated.getParts());
            existing.setSparePartIds(updated.getSparePartIds());
        }
        normalize(existing);
        boolean returnParts = Boolean.TRUE.equals(existing.getInventoryApplied()) && MaintenanceRecords.isCancelled(existing);
        if (returnParts) {
            existing.setInventoryApplied(false);
        }
        boolean consume = closeIfCompleted(existing);

        MaintenanceRecord saved = maintenanceRecordRepository.save(existing);
        if (returnParts) {
            returnInventory(saved, "Orden cancelada", username);
        }
        if (consume) {
            consumeInventory(saved, username);
        }
        afterChange(saved, username);
        return saved;
    }

    public void delete(String id) {
        delete(id, null);
    }

    /** Elimina la orden; si ya habia descontado repuestos, estos regresan al inventario. */
    public void delete(String id, String username) {
        MaintenanceRecord existing = findById(id);
        maintenanceRecordRepository.delete(existing);
        if (Boolean.TRUE.equals(existing.getInventoryApplied())) {
            returnInventory(existing, "Orden eliminada", username);
        }
        predictiveJobs.runForVehicle(existing.getVehicleId());
    }

    /** Limpia componentes, unifica repuestos repetidos y calcula el costo si no se indico. */
    private void normalize(MaintenanceRecord record) {
        if (record.getComponents() != null) {
            record.setComponents(record.getComponents().stream()
                    .filter(Objects::nonNull)
                    .map(String::trim)
                    .filter(c -> !c.isBlank())
                    .distinct()
                    .toList());
        }

        List<UsedPart> parts = record.getParts();
        if ((parts == null || parts.isEmpty()) && record.getSparePartIds() != null) {
            // Compatibilidad con registros anteriores que solo guardaban los IDs.
            parts = record.getSparePartIds().stream()
                    .filter(Objects::nonNull)
                    .map(partId -> new UsedPart(partId, 1))
                    .toList();
        }
        Map<String, Integer> merged = new LinkedHashMap<>();
        if (parts != null) {
            for (UsedPart part : parts) {
                if (part == null || part.getSparePartId() == null || part.getSparePartId().isBlank()) {
                    continue;
                }
                int quantity = part.getQuantity() == null ? 1 : part.getQuantity();
                if (quantity <= 0) {
                    throw new IllegalArgumentException("La cantidad de cada repuesto debe ser mayor que cero");
                }
                sparePartService.findById(part.getSparePartId());
                merged.merge(part.getSparePartId(), quantity, Integer::sum);
            }
        }
        List<UsedPart> normalized = new ArrayList<>();
        merged.forEach((partId, quantity) -> normalized.add(new UsedPart(partId, quantity)));
        record.setParts(normalized);
        record.setSparePartIds(normalized.stream().map(UsedPart::getSparePartId).toList());

        if ((record.getTotalCost() == null || record.getTotalCost() == 0) && !normalized.isEmpty()) {
            double cost = normalized.stream()
                    .mapToDouble(p -> {
                        SparePart part = sparePartService.findById(p.getSparePartId());
                        return part.getUnitCost() * p.getQuantity();
                    })
                    .sum();
            record.setTotalCost(Math.round(cost * 100.0) / 100.0);
        }
    }

    /**
     * Al completar la orden fija la fecha de cierre y valida el stock. Devuelve
     * true cuando hay que descontar los repuestos (se hace despues de guardar
     * para que el kardex quede enlazado con el ID de la orden).
     */
    private boolean closeIfCompleted(MaintenanceRecord record) {
        if (!MaintenanceRecords.isCompleted(record)) {
            return false;
        }
        if (record.getCompletedDate() == null) {
            record.setCompletedDate(LocalDate.now(clock));
        }
        if (Boolean.TRUE.equals(record.getInventoryApplied()) || record.getParts() == null || record.getParts().isEmpty()) {
            return false;
        }
        // Se valida todo antes de descontar para no dejar el inventario a medias.
        for (UsedPart used : record.getParts()) {
            SparePart part = sparePartService.findById(used.getSparePartId());
            if (part.getStock() < used.getQuantity()) {
                throw new IllegalArgumentException("Stock insuficiente de " + part.getName() + " (" + part.getSku()
                        + "): disponible " + part.getStock() + ", requerido " + used.getQuantity());
            }
        }
        record.setInventoryApplied(true);
        return true;
    }

    /** Salida de inventario por consumo en la orden, valorizada al costo promedio. */
    private void consumeInventory(MaintenanceRecord record, String username) {
        for (UsedPart used : record.getParts()) {
            SparePart part = sparePartService.findById(used.getSparePartId());
            stockMovementService.ensureInitialBalance(part);
            stockMovementService.registerAutomatic(part, new StockMovementService.Movement(
                    MovementType.ORDER_CONSUMPTION, used.getQuantity(), null, record.getCompletedDate(),
                    orderReference(record), record.getId(), null, null, username));
        }
    }

    /** Reingreso de los repuestos de una orden cancelada o eliminada. */
    private void returnInventory(MaintenanceRecord record, String reason, String username) {
        if (record.getParts() == null) {
            return;
        }
        for (UsedPart used : record.getParts()) {
            SparePart part;
            try {
                part = sparePartService.findById(used.getSparePartId());
            } catch (ResourceNotFoundException e) {
                continue; // el repuesto ya no existe
            }
            stockMovementService.ensureInitialBalance(part);
            stockMovementService.registerAutomatic(part, new StockMovementService.Movement(
                    MovementType.ORDER_RETURN, used.getQuantity(), null, null,
                    orderReference(record), record.getId(), null, reason, username));
        }
    }

    private static String orderReference(MaintenanceRecord record) {
        String id = record.getId();
        return "OT-" + (id == null ? "" : id.substring(Math.max(0, id.length() - 6)).toUpperCase());
    }

    private void afterChange(MaintenanceRecord record, String username) {
        if (MaintenanceRecords.isCompleted(record)) {
            vehicleService.registerServiceMileage(record.getVehicleId(), record.getCompletedDate(),
                    record.getMileageAtService(), username);
        }
        predictiveJobs.runForVehicle(record.getVehicleId());
    }
}
