package com.grupone.maintenance.service;

import com.grupone.maintenance.dto.KardexResponse;
import com.grupone.maintenance.exception.ResourceNotFoundException;
import com.grupone.maintenance.model.MovementType;
import com.grupone.maintenance.model.SparePart;
import com.grupone.maintenance.model.StockMovement;
import com.grupone.maintenance.repository.SparePartRepository;
import com.grupone.maintenance.repository.StockMovementRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;

/**
 * Kardex valorizado de repuestos con el metodo de costo promedio ponderado.
 * Todo cambio de existencias pasa por aqui y queda registrado con su saldo.
 *
 * <ul>
 *   <li>Entrada con costo (compra): costo promedio = (saldo x promedio + cantidad x costo) / (saldo + cantidad).</li>
 *   <li>Salidas y ajustes: se valorizan al costo promedio vigente y no lo modifican.</li>
 * </ul>
 */
@Service
public class StockMovementService {

    private static final Logger log = LoggerFactory.getLogger(StockMovementService.class);

    private final StockMovementRepository movementRepository;
    private final SparePartRepository sparePartRepository;
    private final Clock clock;

    public StockMovementService(StockMovementRepository movementRepository,
                                SparePartRepository sparePartRepository,
                                Clock clock) {
        this.movementRepository = movementRepository;
        this.sparePartRepository = sparePartRepository;
        this.clock = clock;
    }

    /** Datos de un movimiento a registrar. */
    public record Movement(MovementType type, int quantity, Double unitCost, LocalDate date,
                           String reference, String maintenanceRecordId, String supplier,
                           String notes, String user) {
    }

    public StockMovement register(String sparePartId, Movement m) {
        SparePart part = sparePartRepository.findById(sparePartId)
                .orElseThrow(() -> new ResourceNotFoundException("Spare part not found: " + sparePartId));
        return register(part, m);
    }

    /** Registra el movimiento, actualiza existencia y costo promedio del repuesto y guarda ambos. */
    public StockMovement register(SparePart part, Movement m) {
        return register(part, m, false);
    }

    /**
     * Movimiento generado por el sistema (ordenes, ajustes por edicion): si la
     * fecha cae antes del ultimo movimiento o en el futuro se ajusta para no
     * romper el orden cronologico del kardex.
     */
    public StockMovement registerAutomatic(SparePart part, Movement m) {
        return register(part, m, true);
    }

    private StockMovement register(SparePart part, Movement m, boolean clampDate) {
        if (m.quantity() <= 0) {
            throw new IllegalArgumentException("La cantidad debe ser mayor que cero");
        }
        LocalDate today = LocalDate.now(clock);
        LocalDate date = m.date() != null ? m.date() : today;
        Optional<StockMovement> last = part.getId() == null ? Optional.empty()
                : movementRepository.findFirstBySparePartIdOrderByCreatedAtDesc(part.getId());
        LocalDate lastDate = last.map(StockMovement::getDate).orElse(null);
        if (clampDate) {
            if (date.isAfter(today)) {
                date = today;
            }
            if (lastDate != null && date.isBefore(lastDate)) {
                date = lastDate;
            }
        }
        if (date.isAfter(today)) {
            throw new IllegalArgumentException("La fecha del movimiento no puede ser futura");
        }
        if (lastDate != null && date.isBefore(lastDate)) {
            throw new IllegalArgumentException("La fecha no puede ser anterior al último movimiento del kardex ("
                    + lastDate + ")");
        }

        int stock = part.getStock() != null ? part.getStock() : 0;
        double average = part.getUnitCost() != null ? part.getUnitCost() : 0;
        MovementType type = m.type();
        double movementCost;
        int newStock;
        double newAverage = average;

        if (type.isInbound()) {
            newStock = stock + m.quantity();
            boolean valued = type == MovementType.PURCHASE || type == MovementType.INITIAL;
            movementCost = valued && m.unitCost() != null ? m.unitCost() : average;
            if (type == MovementType.PURCHASE && m.unitCost() == null) {
                throw new IllegalArgumentException("Indique el costo unitario de la compra");
            }
            newAverage = newStock > 0 ? (stock * average + m.quantity() * movementCost) / newStock : movementCost;
        } else {
            if (m.quantity() > stock) {
                throw new IllegalArgumentException("Stock insuficiente de " + part.getName() + " (" + part.getSku()
                        + "): disponible " + stock + ", requerido " + m.quantity());
            }
            newStock = stock - m.quantity();
            movementCost = average;
        }

        StockMovement movement = new StockMovement();
        movement.setSparePartId(part.getId());
        movement.setSku(part.getSku());
        movement.setPartName(part.getName());
        movement.setDate(date);
        Instant createdAt = Instant.now(clock);
        Instant lastCreated = last.map(StockMovement::getCreatedAt).orElse(null);
        if (lastCreated != null && !createdAt.isAfter(lastCreated)) {
            createdAt = lastCreated.plusMillis(1);
        }
        movement.setCreatedAt(createdAt);
        movement.setType(type);
        movement.setQuantity(m.quantity());
        movement.setUnitCost(round(movementCost));
        movement.setTotalCost(round(movementCost * m.quantity()));
        movement.setBalanceQuantity(newStock);
        movement.setAverageCost(round(newAverage));
        movement.setBalanceValue(round(newStock * newAverage));
        movement.setReference(m.reference());
        movement.setMaintenanceRecordId(m.maintenanceRecordId());
        movement.setSupplier(m.supplier());
        movement.setNotes(m.notes());
        movement.setUser(m.user());

        part.setStock(newStock);
        part.setUnitCost(round(newAverage));
        sparePartRepository.save(part);
        return movementRepository.save(movement);
    }

    /** Ajuste por diferencia (positivo o negativo) usado por el endpoint de stock y la edicion del repuesto. */
    public void adjust(SparePart part, int delta, String notes, String user) {
        if (delta == 0) {
            return;
        }
        MovementType type = delta > 0 ? MovementType.ADJUSTMENT_IN : MovementType.ADJUSTMENT_OUT;
        registerAutomatic(part, new Movement(type, Math.abs(delta), null, null, null, null, null, notes, user));
    }

    public List<StockMovement> findBySparePart(String sparePartId) {
        return movementRepository.findBySparePartIdOrderByCreatedAtAsc(sparePartId);
    }

    public List<StockMovement> findByMaintenanceRecord(String maintenanceRecordId) {
        return movementRepository.findByMaintenanceRecordId(maintenanceRecordId);
    }

    /** Movimientos de todos los repuestos con filtros opcionales, del mas reciente al mas antiguo. */
    public List<StockMovement> findAll(LocalDate from, LocalDate to, MovementType type, String sparePartId) {
        return movementRepository.findAll().stream()
                .filter(m -> sparePartId == null || sparePartId.isBlank() || sparePartId.equals(m.getSparePartId()))
                .filter(m -> type == null || m.getType() == type)
                .filter(m -> from == null || (m.getDate() != null && !m.getDate().isBefore(from)))
                .filter(m -> to == null || (m.getDate() != null && !m.getDate().isAfter(to)))
                .sorted(Comparator.comparing(StockMovement::getCreatedAt, Comparator.nullsLast(Comparator.reverseOrder())))
                .toList();
    }

    /** Kardex del periodo con saldo inicial, totales de entradas y salidas y saldo final. */
    public KardexResponse kardex(String sparePartId, LocalDate from, LocalDate to) {
        SparePart part = sparePartRepository.findById(sparePartId)
                .orElseThrow(() -> new ResourceNotFoundException("Spare part not found: " + sparePartId));
        List<StockMovement> all = findBySparePart(sparePartId);

        int openingQty = 0;
        double openingValue = 0;
        for (StockMovement m : all) {
            if (from != null && m.getDate() != null && m.getDate().isBefore(from)) {
                openingQty = m.getBalanceQuantity();
                openingValue = m.getBalanceValue();
            }
        }
        List<StockMovement> inPeriod = all.stream()
                .filter(m -> from == null || m.getDate() == null || !m.getDate().isBefore(from))
                .filter(m -> to == null || m.getDate() == null || !m.getDate().isAfter(to))
                .toList();

        int totalIn = 0;
        int totalOut = 0;
        double inValue = 0;
        double outValue = 0;
        for (StockMovement m : inPeriod) {
            if (m.getType().isInbound()) {
                totalIn += m.getQuantity();
                inValue += m.getTotalCost();
            } else {
                totalOut += m.getQuantity();
                outValue += m.getTotalCost();
            }
        }
        StockMovement lastInPeriod = inPeriod.isEmpty() ? null : inPeriod.get(inPeriod.size() - 1);
        int closingQty = lastInPeriod != null ? lastInPeriod.getBalanceQuantity() : openingQty;
        double closingValue = lastInPeriod != null ? lastInPeriod.getBalanceValue() : openingValue;
        double closingAverage = lastInPeriod != null ? lastInPeriod.getAverageCost()
                : (openingQty > 0 ? openingValue / openingQty : part.getUnitCost());

        return new KardexResponse(part, from, to, openingQty, round(openingValue), totalIn, totalOut,
                round(inValue), round(outValue), closingQty, round(closingAverage), round(closingValue), inPeriod);
    }

    /**
     * Crea el saldo inicial de los repuestos que aun no tienen kardex (datos
     * anteriores a esta version) para que el historial empiece cuadrado.
     */
    public int ensureInitialBalances() {
        int created = 0;
        for (SparePart part : sparePartRepository.findAll()) {
            if (ensureInitialBalance(part)) {
                created++;
            }
        }
        if (created > 0) {
            log.info("Saldos iniciales de kardex creados: {}", created);
        }
        return created;
    }

    /** Abre el kardex del repuesto con su existencia actual si aun no tiene movimientos. */
    public boolean ensureInitialBalance(SparePart part) {
        if (part.getId() == null || movementRepository.existsBySparePartId(part.getId())) {
            return false;
        }
        int stock = part.getStock() != null ? part.getStock() : 0;
        double cost = part.getUnitCost() != null ? part.getUnitCost() : 0;
        StockMovement movement = new StockMovement();
        movement.setSparePartId(part.getId());
        movement.setSku(part.getSku());
        movement.setPartName(part.getName());
        movement.setDate(LocalDate.now(clock));
        movement.setCreatedAt(Instant.now(clock));
        movement.setType(MovementType.INITIAL);
        movement.setQuantity(stock);
        movement.setUnitCost(round(cost));
        movement.setTotalCost(round(cost * stock));
        movement.setBalanceQuantity(stock);
        movement.setAverageCost(round(cost));
        movement.setBalanceValue(round(cost * stock));
        movement.setNotes("Saldo inicial al activar el kardex");
        movementRepository.save(movement);
        return true;
    }

    public boolean hasMovements(String sparePartId) {
        return sparePartId != null && movementRepository.existsBySparePartId(sparePartId);
    }

    public void deleteBySparePart(String sparePartId) {
        movementRepository.deleteBySparePartIdIn(List.of(sparePartId));
    }

    static double round(double value) {
        return Math.round(value * 100.0) / 100.0;
    }
}
