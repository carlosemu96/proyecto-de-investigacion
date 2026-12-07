package com.grupone.maintenance.service;

import com.grupone.maintenance.dto.ConsumptionAnalysis;
import com.grupone.maintenance.dto.ConsumptionAnalysis.AbcClass;
import com.grupone.maintenance.dto.ConsumptionAnalysis.PartConsumption;
import com.grupone.maintenance.dto.ConsumptionAnalysis.VehicleUsage;
import com.grupone.maintenance.dto.PartPlanning;
import com.grupone.maintenance.model.MaintenanceRecord;
import com.grupone.maintenance.model.MaintenanceType;
import com.grupone.maintenance.model.SparePart;
import com.grupone.maintenance.model.StockMovement;
import com.grupone.maintenance.model.UsedPart;
import com.grupone.maintenance.model.Vehicle;
import com.grupone.maintenance.repository.MaintenanceRecordRepository;
import com.grupone.maintenance.repository.SparePartRepository;
import com.grupone.maintenance.repository.StockMovementRepository;
import com.grupone.maintenance.repository.VehicleRepository;
import org.springframework.stereotype.Service;

import java.time.Clock;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * Analisis de consumo de repuestos en funcion de los vehiculos mas recurrentes:
 * <ol>
 *   <li>Ordena los vehiculos por cantidad de ordenes en el periodo (los N primeros son los "recurrentes").</li>
 *   <li>Por repuesto: entradas y salidas del kardex, consumo en ordenes, cuanto de ese consumo
 *       corresponde a los vehiculos recurrentes, rotacion (salidas / stock promedio) y dias de inventario.</li>
 *   <li>Clasificacion ABC por valor consumido: A hasta el 80 % acumulado, B hasta el 95 %, C el resto.</li>
 * </ol>
 */
@Service
public class PartConsumptionService {

    private final VehicleRepository vehicleRepository;
    private final MaintenanceRecordRepository recordRepository;
    private final SparePartRepository sparePartRepository;
    private final StockMovementRepository movementRepository;
    private final InventoryPlanningService planningService;
    private final Clock clock;

    public PartConsumptionService(VehicleRepository vehicleRepository,
                                  MaintenanceRecordRepository recordRepository,
                                  SparePartRepository sparePartRepository,
                                  StockMovementRepository movementRepository,
                                  InventoryPlanningService planningService,
                                  Clock clock) {
        this.vehicleRepository = vehicleRepository;
        this.recordRepository = recordRepository;
        this.sparePartRepository = sparePartRepository;
        this.movementRepository = movementRepository;
        this.planningService = planningService;
        this.clock = clock;
    }

    public ConsumptionAnalysis analyze(LocalDate from, LocalDate to, Integer top) {
        LocalDate end = to != null ? to : LocalDate.now(clock);
        LocalDate start = from != null ? from : end.minusDays(364);
        if (start.isAfter(end)) {
            throw new IllegalArgumentException("La fecha inicial no puede ser posterior a la final");
        }
        int topN = top != null && top > 0 ? top : 10;
        Map<String, PartPlanning> planning = planningService.planAll().stream()
                .collect(Collectors.toMap(PartPlanning::sparePartId, Function.identity(), (a, b) -> a));
        return analyze(start, end, topN, vehicleRepository.findAll(), recordRepository.findAll(),
                sparePartRepository.findAll(), movementRepository.findAll(), planning);
    }

    static ConsumptionAnalysis analyze(LocalDate from, LocalDate to, int topN, List<Vehicle> vehicles,
                                       List<MaintenanceRecord> records, List<SparePart> parts,
                                       List<StockMovement> movements, Map<String, PartPlanning> planning) {
        Map<String, Vehicle> vehicleById = vehicles.stream()
                .collect(Collectors.toMap(Vehicle::getId, Function.identity(), (a, b) -> a));
        Map<String, SparePart> partById = parts.stream()
                .collect(Collectors.toMap(SparePart::getId, Function.identity(), (a, b) -> a));

        // 1. Ordenes del periodo por vehiculo (sin las canceladas).
        List<MaintenanceRecord> inPeriod = records.stream()
                .filter(r -> r.getVehicleId() != null && !MaintenanceRecords.isCancelled(r))
                .filter(r -> {
                    LocalDate d = MaintenanceRecords.eventDate(r);
                    return d != null && !d.isBefore(from) && !d.isAfter(to);
                })
                .toList();
        Map<String, List<MaintenanceRecord>> byVehicle = inPeriod.stream()
                .collect(Collectors.groupingBy(MaintenanceRecord::getVehicleId));

        List<VehicleUsage> usage = new ArrayList<>();
        for (Map.Entry<String, List<MaintenanceRecord>> e : byVehicle.entrySet()) {
            Vehicle v = vehicleById.get(e.getKey());
            List<MaintenanceRecord> list = e.getValue();
            int units = 0;
            double cost = 0;
            for (MaintenanceRecord r : list) {
                if (!consumes(r)) {
                    continue;
                }
                for (UsedPart u : r.getParts()) {
                    units += u.getQuantity();
                    SparePart p = partById.get(u.getSparePartId());
                    cost += p != null && p.getUnitCost() != null ? p.getUnitCost() * u.getQuantity() : 0;
                }
            }
            int corrective = (int) list.stream().filter(r -> r.getType() == MaintenanceType.CORRECTIVE).count();
            usage.add(new VehicleUsage(0, e.getKey(), v != null ? v.getPlate() : e.getKey(),
                    v != null ? v.getBrand() + " " + v.getModel() : "Vehículo eliminado",
                    v != null ? v.getOwner() : null, list.size(), corrective, list.size() - corrective,
                    units, round(cost), false));
        }
        usage.sort(Comparator.comparingInt(VehicleUsage::orders).reversed()
                .thenComparing(Comparator.comparingInt(VehicleUsage::partsUnits).reversed())
                .thenComparing(VehicleUsage::plate));
        List<VehicleUsage> ranked = new ArrayList<>();
        Set<String> recurrent = new HashSet<>();
        for (int i = 0; i < usage.size(); i++) {
            VehicleUsage u = usage.get(i);
            boolean isRecurrent = i < topN;
            if (isRecurrent) {
                recurrent.add(u.vehicleId());
            }
            ranked.add(new VehicleUsage(i + 1, u.vehicleId(), u.plate(), u.vehicleLabel(), u.owner(), u.orders(),
                    u.corrective(), u.preventive(), u.partsUnits(), u.partsCost(), isRecurrent));
        }
        int recurrentOrders = ranked.stream().filter(VehicleUsage::recurrent).mapToInt(VehicleUsage::orders).sum();

        // 2. Consumo por repuesto y por vehiculo desde las ordenes.
        Map<String, Map<String, Integer>> partVehicleQty = new HashMap<>();
        for (MaintenanceRecord r : inPeriod) {
            if (!consumes(r)) {
                continue;
            }
            for (UsedPart u : r.getParts()) {
                partVehicleQty.computeIfAbsent(u.getSparePartId(), k -> new HashMap<>())
                        .merge(r.getVehicleId(), u.getQuantity(), Integer::sum);
            }
        }

        // 3. Entradas y salidas del kardex en el periodo.
        Map<String, List<StockMovement>> movementsByPart = movements.stream()
                .filter(m -> m.getSparePartId() != null)
                .sorted(Comparator.comparing(StockMovement::getCreatedAt, Comparator.nullsFirst(Comparator.naturalOrder())))
                .collect(Collectors.groupingBy(StockMovement::getSparePartId));
        long periodDays = ChronoUnit.DAYS.between(from, to) + 1;

        List<PartConsumption> rows = new ArrayList<>();
        for (SparePart part : parts) {
            int entries = 0;
            int exits = 0;
            double entriesValue = 0;
            double exitsValue = 0;
            Integer opening = null;
            Integer closing = null;
            for (StockMovement m : movementsByPart.getOrDefault(part.getId(), List.of())) {
                LocalDate d = m.getDate();
                if (d == null) {
                    continue;
                }
                if (d.isBefore(from)) {
                    opening = m.getBalanceQuantity();
                    closing = m.getBalanceQuantity();
                    continue;
                }
                if (d.isAfter(to)) {
                    continue;
                }
                if (opening == null) {
                    opening = 0;
                }
                closing = m.getBalanceQuantity();
                if (m.getType().isInbound()) {
                    entries += m.getQuantity();
                    entriesValue += m.getTotalCost() != null ? m.getTotalCost() : 0;
                } else {
                    exits += m.getQuantity();
                    exitsValue += m.getTotalCost() != null ? m.getTotalCost() : 0;
                }
            }
            Map<String, Integer> perVehicle = partVehicleQty.getOrDefault(part.getId(), Map.of());
            int consumed = perVehicle.values().stream().mapToInt(Integer::intValue).sum();
            int byRecurrent = perVehicle.entrySet().stream().filter(e -> recurrent.contains(e.getKey()))
                    .mapToInt(Map.Entry::getValue).sum();
            List<String> topVehicles = perVehicle.entrySet().stream()
                    .sorted(Map.Entry.<String, Integer>comparingByValue().reversed())
                    .limit(3)
                    .map(e -> {
                        Vehicle v = vehicleById.get(e.getKey());
                        return (v != null ? v.getPlate() : e.getKey()) + " (" + e.getValue() + ")";
                    })
                    .toList();
            Double avgStock = opening != null && closing != null ? round((opening + closing) / 2.0) : null;
            Double rotation = avgStock != null && avgStock > 0 ? round(exits / avgStock) : null;
            Double daysInv = rotation != null && rotation > 0 ? round(periodDays / rotation) : null;
            PartPlanning plan = planning.get(part.getId());
            rows.add(new PartConsumption(part.getId(), part.getSku(), part.getName(), part.getCategory(),
                    part.getBrand(), part.getStock() != null ? part.getStock() : 0, entries, round(entriesValue),
                    exits, round(exitsValue), consumed, byRecurrent,
                    consumed > 0 ? round(100.0 * byRecurrent / consumed) : 0, perVehicle.size(), topVehicles,
                    avgStock, rotation, daysInv, "C", 0,
                    plan != null ? plan.status() : null, plan != null ? plan.eoq() : null,
                    plan != null ? plan.reorderPoint() : 0));
        }

        // 4. Clasificacion ABC por valor de las salidas.
        double totalValue = rows.stream().mapToDouble(PartConsumption::exitsValue).sum();
        List<PartConsumption> byValue = rows.stream()
                .sorted(Comparator.comparingDouble(PartConsumption::exitsValue).reversed())
                .toList();
        Map<String, String> abc = new HashMap<>();
        Map<String, Double> share = new HashMap<>();
        double cumulative = 0;
        for (PartConsumption r : byValue) {
            double s = totalValue > 0 ? 100.0 * r.exitsValue() / totalValue : 0;
            double before = cumulative;
            cumulative += s;
            String cls = r.exitsValue() <= 0 ? "C" : before < 80 ? "A" : before < 95 ? "B" : "C";
            abc.put(r.sparePartId(), cls);
            share.put(r.sparePartId(), round(s));
        }
        List<PartConsumption> classified = rows.stream()
                .map(r -> new PartConsumption(r.sparePartId(), r.sku(), r.name(), r.category(), r.brand(), r.stock(),
                        r.entries(), r.entriesValue(), r.exits(), r.exitsValue(), r.consumedInOrders(),
                        r.consumedByRecurrent(), r.recurrentShare(), r.vehiclesUsing(), r.topVehicles(),
                        r.averageStock(), r.rotation(), r.daysOfInventory(), abc.get(r.sparePartId()),
                        share.getOrDefault(r.sparePartId(), 0.0), r.stockStatus(), r.eoq(), r.reorderPoint()))
                .sorted(Comparator.comparingInt(PartConsumption::consumedByRecurrent).reversed()
                        .thenComparing(Comparator.comparingInt(PartConsumption::exits).reversed())
                        .thenComparing(PartConsumption::name, Comparator.nullsLast(Comparator.naturalOrder())))
                .toList();

        List<AbcClass> summary = new ArrayList<>();
        for (String cls : List.of("A", "B", "C")) {
            List<PartConsumption> inClass = classified.stream().filter(r -> cls.equals(r.abcClass())).toList();
            double value = inClass.stream().mapToDouble(PartConsumption::exitsValue).sum();
            summary.add(new AbcClass(cls, inClass.size(),
                    classified.isEmpty() ? 0 : round(100.0 * inClass.size() / classified.size()),
                    round(value), totalValue > 0 ? round(100.0 * value / totalValue) : 0));
        }

        return new ConsumptionAnalysis(from, to, topN, inPeriod.size(), recurrentOrders,
                inPeriod.isEmpty() ? 0 : round(100.0 * recurrentOrders / inPeriod.size()),
                ranked, classified, summary);
    }

    private static boolean consumes(MaintenanceRecord r) {
        return MaintenanceRecords.isCompleted(r) && r.getParts() != null && !r.getParts().isEmpty()
                && r.getParts().stream().allMatch(u -> u.getSparePartId() != null && u.getQuantity() != null)
                && r.getParts().stream().map(UsedPart::getSparePartId).allMatch(Objects::nonNull);
    }

    private static double round(double v) {
        return Math.round(v * 100.0) / 100.0;
    }
}
