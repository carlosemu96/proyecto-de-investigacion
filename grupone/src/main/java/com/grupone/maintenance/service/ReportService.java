package com.grupone.maintenance.service;

import com.grupone.maintenance.dto.ConsumptionAnalysis;
import com.grupone.maintenance.dto.KardexResponse;
import com.grupone.maintenance.dto.PartPlanning;
import com.grupone.maintenance.dto.KpiResponse;
import com.grupone.maintenance.dto.ModelEvaluationResponse;
import com.grupone.maintenance.model.MaintenanceRecord;
import com.grupone.maintenance.model.MaintenanceType;
import com.grupone.maintenance.model.PartCategory;
import com.grupone.maintenance.model.SparePart;
import com.grupone.maintenance.model.StockMovement;
import com.grupone.maintenance.model.UsedPart;
import com.grupone.maintenance.model.Vehicle;
import com.grupone.maintenance.repository.MaintenanceRecordRepository;
import com.grupone.maintenance.repository.SparePartRepository;
import com.grupone.maintenance.repository.VehicleRepository;
import com.lowagie.text.Document;
import com.lowagie.text.Element;
import com.lowagie.text.Font;
import com.lowagie.text.PageSize;
import com.lowagie.text.Paragraph;
import com.lowagie.text.Phrase;
import com.lowagie.text.pdf.PdfPCell;
import com.lowagie.text.pdf.PdfPTable;
import com.lowagie.text.pdf.PdfWriter;
import org.apache.poi.ss.usermodel.Cell;
import org.apache.poi.ss.usermodel.CellStyle;
import org.apache.poi.ss.usermodel.FillPatternType;
import org.apache.poi.ss.usermodel.IndexedColors;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.springframework.stereotype.Service;

import java.awt.Color;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * Generacion de reportes descargables (HU-13) en PDF (OpenPDF) y hoja de
 * calculo (Apache POI): mantenimientos, indicadores y consumo de repuestos.
 */
@Service
public class ReportService {

    public enum ReportType { MAINTENANCE, KPIS, PARTS, KARDEX, MODEL, INVENTORY, CONSUMPTION }

    public enum ReportFormat { PDF, XLSX }

    /** Filtros comunes de los reportes; todos son opcionales. */
    public record ReportFilters(LocalDate from, LocalDate to, String vehicleId, MaintenanceType maintenanceType,
                                String sparePartId, String category) {
    }

    /** Contenido tabular independiente del formato de salida. */
    public record ReportData(String title, String subtitle, List<String> summary,
                             List<String> headers, List<List<String>> rows) {
    }

    private static final DateTimeFormatter STAMP = DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm");

    private final MaintenanceRecordRepository maintenanceRecordRepository;
    private final VehicleRepository vehicleRepository;
    private final SparePartRepository sparePartRepository;
    private final KpiService kpiService;
    private final StockMovementService stockMovementService;
    private final ModelEvaluationService modelEvaluationService;
    private final InventoryPlanningService inventoryPlanningService;
    private final PartConsumptionService partConsumptionService;
    private final Clock clock;

    public ReportService(MaintenanceRecordRepository maintenanceRecordRepository,
                         VehicleRepository vehicleRepository,
                         SparePartRepository sparePartRepository,
                         KpiService kpiService,
                         StockMovementService stockMovementService,
                         ModelEvaluationService modelEvaluationService,
                         InventoryPlanningService inventoryPlanningService,
                         PartConsumptionService partConsumptionService,
                         Clock clock) {
        this.maintenanceRecordRepository = maintenanceRecordRepository;
        this.vehicleRepository = vehicleRepository;
        this.sparePartRepository = sparePartRepository;
        this.kpiService = kpiService;
        this.stockMovementService = stockMovementService;
        this.modelEvaluationService = modelEvaluationService;
        this.inventoryPlanningService = inventoryPlanningService;
        this.partConsumptionService = partConsumptionService;
        this.clock = clock;
    }

    public byte[] generate(ReportType type, ReportFormat format, ReportFilters f) {
        ReportData data = switch (type) {
            case MAINTENANCE -> maintenanceReport(f.from(), f.to(), f.vehicleId(), f.maintenanceType(), f.sparePartId());
            case KPIS -> kpiReport(f.from(), f.to());
            case PARTS -> isBlank(f.sparePartId())
                    ? partsReport(f.from(), f.to(), f.vehicleId(), f.category())
                    : partDetailReport(f.from(), f.to(), f.vehicleId(), f.sparePartId());
            case KARDEX -> {
                if (isBlank(f.sparePartId())) {
                    throw new IllegalArgumentException("Seleccione el repuesto para generar su kardex");
                }
                yield kardexReport(stockMovementService.kardex(f.sparePartId(), f.from(), f.to()));
            }
            case MODEL -> modelReport(modelEvaluationService.evaluate(
                    new ModelEvaluationService.Options(f.from(), f.to(), f.vehicleId(), null, null, null)));
            case INVENTORY -> inventoryReport(inventoryPlanningService.planAll(), f.category());
            case CONSUMPTION -> consumptionReport(partConsumptionService.analyze(f.from(), f.to(), null));
        };
        return format == ReportFormat.PDF ? toPdf(data) : toXlsx(data);
    }

    ReportData maintenanceReport(LocalDate from, LocalDate to, String vehicleId, MaintenanceType type) {
        return maintenanceReport(from, to, vehicleId, type, null);
    }

    ReportData maintenanceReport(LocalDate from, LocalDate to, String vehicleId, MaintenanceType type, String sparePartId) {
        Map<String, Vehicle> vehicles = vehicles();
        List<MaintenanceRecord> records = filteredRecords(from, to, vehicleId).stream()
                .filter(r -> type == null || r.getType() == type)
                .filter(r -> isBlank(sparePartId) || quantityOf(r, sparePartId) > 0)
                .sorted(Comparator.comparing(MaintenanceRecords::eventDate, Comparator.nullsLast(Comparator.naturalOrder())))
                .toList();
        List<List<String>> rows = new ArrayList<>();
        double total = 0;
        for (MaintenanceRecord r : records) {
            Vehicle v = vehicles.get(r.getVehicleId());
            double cost = r.getTotalCost() != null ? r.getTotalCost() : 0;
            total += cost;
            rows.add(List.of(
                    text(MaintenanceRecords.eventDate(r)),
                    v != null ? v.getPlate() : "-",
                    v != null ? v.getBrand() + " " + v.getModel() : "No disponible",
                    typeLabel(r.getType()),
                    statusLabel(r.getStatus()),
                    r.getComponents() != null ? String.join(", ", r.getComponents()) : "",
                    r.getMechanic() != null ? r.getMechanic() : "",
                    r.getMileageAtService() != null ? String.format(Locale.US, "%,d", r.getMileageAtService()) : "",
                    money(cost)));
        }
        List<String> summary = new ArrayList<>(List.of("Total de registros: " + records.size(), "Costo total: " + money(total)));
        if (!isBlank(sparePartId)) {
            SparePart part = sparePartRepository.findById(sparePartId).orElse(null);
            summary.add(0, "Órdenes que usaron el repuesto: " + (part != null ? part.getName() + " (" + part.getSku() + ")" : sparePartId));
        }
        return new ReportData("Reporte de Mantenimientos", period(from, to),
                summary,
                List.of("Fecha", "Patente", "Vehículo", "Tipo", "Estado", "Componentes", "Mecánico", "Km", "Costo"),
                rows);
    }

    ReportData kpiReport(LocalDate from, LocalDate to) {
        KpiResponse k = kpiService.compute(from, to);
        List<String> summary = List.of(
                "Disponibilidad de la flota: " + k.fleetAvailability() + " %",
                "MTBF: " + k.mtbfDays() + " días   |   MTTR: " + k.mttrDays() + " días",
                "Mantenimiento planificado: " + k.plannedPercentage() + " %",
                "Frecuencia de fallas: " + k.failureFrequency() + " fallas/vehículo/mes",
                "Mantenimientos: " + k.totalMaintenances() + "   |   Fallas: " + k.totalFailures()
                        + "   |   Costo total: " + money(k.totalCost()),
                "Vehículos en riesgo alto: " + k.highRiskVehicles() + "   |   medio: " + k.mediumRiskVehicles());
        List<List<String>> rows = k.vehicleKpis().stream()
                .map(v -> List.of(
                        v.plate(),
                        v.label(),
                        String.valueOf(v.failures()),
                        String.valueOf(v.mtbfDays()),
                        String.valueOf(v.mttrDays()),
                        v.availability() + " %",
                        v.riskIndex() != null ? String.valueOf(v.riskIndex()) : "-",
                        riskLabel(v.riskLevel())))
                .toList();
        return new ReportData("Reporte de Indicadores de Mantenimiento", period(k.from(), k.to()), summary,
                List.of("Patente", "Vehículo", "Fallas", "MTBF (días)", "MTTR (días)", "Disponibilidad", "Índice de riesgo", "Nivel"),
                rows);
    }

    ReportData partsReport(LocalDate from, LocalDate to, String vehicleId) {
        return partsReport(from, to, vehicleId, null);
    }

    ReportData partsReport(LocalDate from, LocalDate to, String vehicleId, String category) {
        String categoryCode = isBlank(category) ? null
                : PartCategory.resolve(category).map(Enum::name).orElse(category.trim());
        Map<String, SparePart> parts = sparePartRepository.findAll().stream()
                .filter(p -> categoryCode == null || categoryCode.equalsIgnoreCase(p.getCategory()))
                .collect(Collectors.toMap(SparePart::getId, Function.identity()));
        Map<String, Integer> consumed = new LinkedHashMap<>();
        for (MaintenanceRecord r : filteredRecords(from, to, vehicleId)) {
            if (r.getParts() != null) {
                for (UsedPart used : r.getParts()) {
                    consumed.merge(used.getSparePartId(), used.getQuantity() != null ? used.getQuantity() : 1, Integer::sum);
                }
            } else if (r.getSparePartIds() != null) {
                r.getSparePartIds().forEach(id -> consumed.merge(id, 1, Integer::sum));
            }
        }
        List<List<String>> rows = new ArrayList<>();
        double total = 0;
        for (Map.Entry<String, Integer> entry : consumed.entrySet()) {
            SparePart p = parts.get(entry.getKey());
            if (p == null) {
                continue;
            }
            double cost = p.getUnitCost() * entry.getValue();
            total += cost;
            rows.add(List.of(p.getSku(), p.getName(), nullToDash(p.getBrand()), categoryLabel(p.getCategory()),
                    String.valueOf(entry.getValue()), money(p.getUnitCost()), money(cost),
                    String.valueOf(p.getStock()), String.valueOf(p.getMinStock())));
        }
        rows.sort(Comparator.comparing((List<String> row) -> Integer.parseInt(row.get(4))).reversed());
        List<String> summary = new ArrayList<>(List.of("Repuestos distintos consumidos: " + rows.size(),
                "Costo total de repuestos: " + money(total)));
        if (categoryCode != null) {
            summary.add(0, "Categoría: " + categoryLabel(categoryCode));
        }
        return new ReportData("Reporte de Consumo de Repuestos", period(from, to), summary,
                List.of("SKU", "Repuesto", "Marca", "Categoría", "Cantidad", "Costo unitario", "Costo total",
                        "Stock actual", "Stock mínimo"),
                rows);
    }

    /**
     * Reporte de un solo repuesto: cada orden de mantenimiento en la que se uso,
     * con vehiculo, cantidad y costo, mas el resumen de consumo y existencias.
     */
    ReportData partDetailReport(LocalDate from, LocalDate to, String vehicleId, String sparePartId) {
        SparePart part = sparePartRepository.findById(sparePartId)
                .orElseThrow(() -> new IllegalArgumentException("Repuesto no encontrado: " + sparePartId));
        Map<String, Vehicle> vehicles = vehicles();
        List<MaintenanceRecord> records = filteredRecords(from, to, vehicleId).stream()
                .filter(r -> quantityOf(r, sparePartId) > 0)
                .sorted(Comparator.comparing(MaintenanceRecords::eventDate, Comparator.nullsLast(Comparator.naturalOrder())))
                .toList();

        List<List<String>> rows = new ArrayList<>();
        int units = 0;
        for (MaintenanceRecord r : records) {
            Vehicle v = vehicles.get(r.getVehicleId());
            int quantity = quantityOf(r, sparePartId);
            units += quantity;
            rows.add(List.of(
                    text(MaintenanceRecords.eventDate(r)),
                    v != null ? v.getPlate() : "-",
                    v != null ? v.getBrand() + " " + v.getModel() : "No disponible",
                    typeLabel(r.getType()),
                    statusLabel(r.getStatus()),
                    r.getMechanic() != null ? r.getMechanic() : "",
                    String.valueOf(quantity),
                    money(part.getUnitCost() * quantity)));
        }
        long vehiclesServed = records.stream().map(MaintenanceRecord::getVehicleId).distinct().count();
        List<String> summary = List.of(
                "Repuesto: " + part.getName() + "   |   SKU: " + part.getSku() + "   |   Marca: " + nullToDash(part.getBrand())
                        + "   |   Categoría: " + categoryLabel(part.getCategory()),
                "Unidades consumidas: " + units + "   |   Órdenes: " + records.size() + "   |   Vehículos atendidos: " + vehiclesServed,
                "Costo total (costo unitario actual " + money(part.getUnitCost()) + "): " + money(part.getUnitCost() * units),
                "Existencia actual: " + part.getStock() + "   |   Stock mínimo: " + part.getMinStock()
                        + (part.getStock() <= part.getMinStock() ? "   |   REPONER" : ""));
        return new ReportData("Reporte de Repuesto: " + part.getName(), period(from, to), summary,
                List.of("Fecha", "Patente", "Vehículo", "Tipo", "Estado", "Mecánico", "Cantidad", "Costo"),
                rows);
    }

    /** Kardex valorizado: saldo inicial, cada movimiento con su saldo y costo promedio, y saldo final. */
    ReportData kardexReport(KardexResponse k) {
        SparePart part = k.part();
        List<List<String>> rows = new ArrayList<>();
        rows.add(List.of(k.from() != null ? text(k.from()) : "-", "Saldo inicial", "", "", "", "", "",
                String.valueOf(k.openingQuantity()),
                k.openingQuantity() > 0 ? money(k.openingValue() / k.openingQuantity()) : money(0),
                money(k.openingValue())));
        for (StockMovement m : k.movements()) {
            boolean in = m.getType().isInbound();
            String detail = java.util.stream.Stream.of(m.getReference(), m.getSupplier(), m.getNotes())
                    .filter(v -> v != null && !v.isBlank())
                    .collect(Collectors.joining(" · "));
            rows.add(List.of(
                    text(m.getDate()),
                    m.getType().getLabel(),
                    detail,
                    in ? String.valueOf(m.getQuantity()) : "",
                    in ? "" : String.valueOf(m.getQuantity()),
                    money(m.getUnitCost()),
                    (in ? "+" : "-") + money(m.getTotalCost()),
                    String.valueOf(m.getBalanceQuantity()),
                    money(m.getAverageCost()),
                    money(m.getBalanceValue())));
        }
        List<String> summary = List.of(
                "Repuesto: " + part.getName() + "   |   SKU: " + part.getSku() + "   |   Marca: " + nullToDash(part.getBrand())
                        + "   |   Categoría: " + categoryLabel(part.getCategory()),
                "Método de valuación: costo promedio ponderado",
                "Saldo inicial: " + k.openingQuantity() + " u. (" + money(k.openingValue()) + ")   |   Entradas: "
                        + k.totalIn() + " u. (" + money(k.totalInValue()) + ")   |   Salidas: " + k.totalOut()
                        + " u. (" + money(k.totalOutValue()) + ")",
                "Saldo final: " + k.closingQuantity() + " u.   |   Costo promedio: " + money(k.closingAverageCost())
                        + "   |   Valor del inventario: " + money(k.closingValue()));
        return new ReportData("Kardex de Repuesto: " + part.getName(), period(k.from(), k.to()), summary,
                List.of("Fecha", "Movimiento", "Referencia / detalle", "Entrada", "Salida", "Costo unit.",
                        "Costo total", "Saldo", "Costo prom.", "Valor saldo"),
                rows);
    }

    /** Precision del modelo predictivo: metricas de error, matriz de confusion y detalle de cada servicio evaluado. */
    ReportData modelReport(ModelEvaluationResponse e) {
        ModelEvaluationResponse.Regression r = e.regression();
        ModelEvaluationResponse.Classification c = e.classification();
        List<String> summary = new ArrayList<>();
        summary.add("Servicios evaluados: " + r.samples() + "   |   MAE: " + num(r.maeDays()) + " días   |   RMSE: "
                + num(r.rmseDays()) + " días   |   Mediana |error|: " + num(r.medianAbsDays()) + " días   |   Sesgo: "
                + num(r.biasDays()) + " días");
        summary.add("Aciertos dentro de ±7 días: " + pctText(r.within7()) + "   |   ±15 días: " + pctText(r.within15())
                + "   |   ±30 días: " + pctText(r.within30()) + "   |   MAE kilometraje: " + num(r.maeKm()) + " km");
        summary.add("Matriz de confusión (umbral " + e.riskThreshold() + ", horizonte " + e.horizonDays() + " días): VP "
                + c.truePositives() + ", FP " + c.falsePositives() + ", VN " + c.trueNegatives() + ", FN "
                + c.falseNegatives() + "   |   Precisión " + pctText(c.precision()) + ", Recall " + pctText(c.recall())
                + ", Especificidad " + pctText(c.specificity()) + ", Exactitud " + pctText(c.accuracy())
                + ", F1 " + pctText(c.f1()));
        summary.addAll(e.interpretation());
        List<List<String>> rows = new ArrayList<>();
        for (ModelEvaluationResponse.Sample s : e.samples()) {
            rows.add(List.of(
                    nullToDash(s.plate()),
                    s.component(),
                    text(s.asOf()),
                    text(s.estimatedDate()),
                    text(s.actualDate()),
                    String.valueOf(s.errorDays()),
                    s.targetKm() != null ? String.valueOf(s.targetKm()) : "-",
                    s.actualKm() != null ? String.valueOf(s.actualKm()) : "-",
                    s.errorKm() != null ? String.valueOf(s.errorKm()) : "-",
                    riskLabel(s.riskLevel())));
        }
        return new ReportData("Precisión del Modelo Predictivo", period(e.from(), e.to()), summary,
                List.of("Patente", "Componente", "Fecha corte", "Fecha estimada", "Fecha real", "Error (días)",
                        "Km objetivo", "Km real", "Error (km)", "Riesgo al corte"),
                rows);
    }

    /** Semaforo de inventario con EOQ, punto de reorden y pedido sugerido de cada repuesto. */
    ReportData inventoryReport(List<PartPlanning> plans, String category) {
        List<PartPlanning> list = plans.stream()
                .filter(p -> isBlank(category) || category.equalsIgnoreCase(p.category()))
                .toList();
        long red = list.stream().filter(p -> InventoryPlanningService.RED.equals(p.status())).count();
        long yellow = list.stream().filter(p -> InventoryPlanningService.YELLOW.equals(p.status())).count();
        long green = list.size() - red - yellow;
        double totalCost = list.stream().mapToDouble(p -> p.annualTotalCost() != null ? p.annualTotalCost() : 0).sum();
        List<String> summary = List.of(
                "Semáforo: " + red + " en ROJO (pedir ya), " + yellow + " en AMARILLO (preparar pedido), " + green
                        + " en VERDE (stock suficiente)" + (isBlank(category) ? "" : "   |   Categoría: " + categoryLabel(category)),
                "Modelo EOQ clásico con reposición instantánea: Q* = raíz(2DS/H); ROP = d·L + SS; SS = z·σd·raíz(L)",
                "Costo anual total de inventario de los repuestos con demanda: " + money(totalCost));
        List<List<String>> rows = new ArrayList<>();
        for (PartPlanning p : list) {
            rows.add(List.of(
                    semaphore(p.status()),
                    p.sku(),
                    p.name(),
                    String.valueOf(p.stock()),
                    p.hasDemand() ? String.format(Locale.ROOT, "%.2f", p.dailyDemand()) : "-",
                    p.hasDemand() ? String.format(Locale.ROOT, "%.0f", p.annualDemand()) : "-",
                    p.eoq() != null ? String.valueOf(p.eoq()) : "-",
                    String.valueOf(p.safetyStock()),
                    String.valueOf(p.reorderPoint()),
                    p.coverageDays() != null ? String.format(Locale.ROOT, "%.0f", p.coverageDays()) : "-",
                    String.valueOf(p.suggestedOrder()),
                    p.annualTotalCost() != null ? money(p.annualTotalCost()) : "-"));
        }
        return new ReportData("Planificación de Inventario (EOQ y Semáforo)",
                "Generado el " + LocalDate.now(clock).format(DateTimeFormatter.ofPattern("dd/MM/yyyy")), summary,
                List.of("Semáforo", "SKU", "Repuesto", "Stock", "d (u/día)", "D (u/año)", "EOQ", "SS", "ROP",
                        "Cobertura (días)", "Pedir", "Costo anual"),
                rows);
    }

    /** Repuestos mas consumidos por los vehiculos recurrentes, con entradas, salidas, rotacion y ABC. */
    ReportData consumptionReport(ConsumptionAnalysis a) {
        List<String> summary = new ArrayList<>();
        summary.add("Órdenes del periodo: " + a.totalOrders() + "   |   Órdenes de los " + a.topVehicles()
                + " vehículos más recurrentes: " + a.recurrentOrders() + " (" + pctText(a.recurrentOrdersShare()) + ")");
        String vehicles = a.vehicles().stream().filter(ConsumptionAnalysis.VehicleUsage::recurrent).limit(10)
                .map(v -> v.plate() + " (" + v.orders() + ")").collect(Collectors.joining(", "));
        summary.add("Vehículos recurrentes (órdenes): " + (vehicles.isEmpty() ? "ninguno" : vehicles));
        summary.add("Clasificación ABC por valor consumido: " + a.abc().stream()
                .map(c -> c.abcClass() + " = " + c.parts() + " repuestos, " + pctText(c.valueShare()) + " del valor")
                .collect(Collectors.joining("; ")));
        List<List<String>> rows = new ArrayList<>();
        for (ConsumptionAnalysis.PartConsumption p : a.parts()) {
            rows.add(List.of(
                    p.abcClass(),
                    p.sku(),
                    p.name(),
                    String.valueOf(p.entries()),
                    String.valueOf(p.exits()),
                    money(p.exitsValue()),
                    String.valueOf(p.consumedByRecurrent()),
                    pctText(p.recurrentShare()),
                    p.rotation() != null ? String.format(Locale.ROOT, "%.2f", p.rotation()) : "-",
                    String.join(", ", p.topVehicles()),
                    semaphore(p.stockStatus())));
        }
        return new ReportData("Consumo de Repuestos por Vehículos Recurrentes", period(a.from(), a.to()), summary,
                List.of("ABC", "SKU", "Repuesto", "Entradas", "Salidas", "Valor salidas", "Consumo recurrentes",
                        "% recurrentes", "Rotación", "Vehículos que más consumen", "Semáforo"),
                rows);
    }

    private static String semaphore(String status) {
        if (status == null) {
            return "-";
        }
        return switch (status) {
            case InventoryPlanningService.RED -> "ROJO";
            case InventoryPlanningService.YELLOW -> "AMARILLO";
            default -> "VERDE";
        };
    }

    private static String num(Double value) {
        return value == null ? "N/D" : String.format(Locale.ROOT, "%.1f", value);
    }

    private static String pctText(Double value) {
        return value == null ? "N/D" : String.format(Locale.ROOT, "%.1f %%", value);
    }

    /** Cantidad de un repuesto usada en una orden (registros antiguos cuentan 1 por ID). */
    static int quantityOf(MaintenanceRecord record, String sparePartId) {
        if (record.getParts() != null && !record.getParts().isEmpty()) {
            return record.getParts().stream()
                    .filter(p -> sparePartId.equals(p.getSparePartId()))
                    .mapToInt(p -> p.getQuantity() != null ? p.getQuantity() : 1)
                    .sum();
        }
        if (record.getSparePartIds() != null) {
            return (int) record.getSparePartIds().stream().filter(sparePartId::equals).count();
        }
        return 0;
    }

    private static boolean isBlank(String value) {
        return value == null || value.isBlank();
    }

    private static String nullToDash(String value) {
        return isBlank(value) ? "-" : value;
    }

    static String categoryLabel(String code) {
        if (code == null) {
            return "-";
        }
        return PartCategory.resolve(code).map(PartCategory::getLabel).orElse(code);
    }

    private List<MaintenanceRecord> filteredRecords(LocalDate from, LocalDate to, String vehicleId) {
        return maintenanceRecordRepository.findAll().stream()
                .filter(r -> !MaintenanceRecords.isCancelled(r))
                .filter(r -> vehicleId == null || vehicleId.isBlank() || vehicleId.equals(r.getVehicleId()))
                .filter(r -> {
                    LocalDate date = MaintenanceRecords.eventDate(r);
                    if (date == null) {
                        return from == null && to == null;
                    }
                    return (from == null || !date.isBefore(from)) && (to == null || !date.isAfter(to));
                })
                .toList();
    }

    private Map<String, Vehicle> vehicles() {
        return vehicleRepository.findAll().stream().collect(Collectors.toMap(Vehicle::getId, Function.identity()));
    }

    // ---------------------------------------------------------------- PDF

    byte[] toPdf(ReportData data) {
        try {
            return buildPdf(data);
        } catch (Exception ex) {
            throw new IllegalStateException("No fue posible generar el PDF", ex);
        }
    }

    private byte[] buildPdf(ReportData data) throws Exception {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        Document document = new Document(PageSize.A4.rotate(), 36, 36, 36, 36);
        PdfWriter.getInstance(document, out);
        document.open();

        Font titleFont = new Font(Font.HELVETICA, 16, Font.BOLD, new Color(30, 64, 175));
        Font subFont = new Font(Font.HELVETICA, 10, Font.NORMAL, Color.DARK_GRAY);
        Font headerFont = new Font(Font.HELVETICA, 9, Font.BOLD, Color.WHITE);
        Font cellFont = new Font(Font.HELVETICA, 8, Font.NORMAL, Color.BLACK);

        document.add(new Paragraph("Grupo NE · Panel de Control de Mantenimiento", subFont));
        Paragraph title = new Paragraph(data.title(), titleFont);
        title.setSpacingBefore(4);
        document.add(title);
        document.add(new Paragraph(data.subtitle() + "   ·   Generado: " + LocalDateTime.now(clock).format(STAMP), subFont));
        for (String line : data.summary()) {
            Paragraph p = new Paragraph(line, cellFont);
            p.setSpacingBefore(2);
            document.add(p);
        }

        PdfPTable table = new PdfPTable(data.headers().size());
        table.setWidthPercentage(100);
        table.setSpacingBefore(12);
        table.setHeaderRows(1);
        for (String header : data.headers()) {
            PdfPCell cell = new PdfPCell(new Phrase(header, headerFont));
            cell.setBackgroundColor(new Color(37, 99, 235));
            cell.setPadding(5);
            cell.setHorizontalAlignment(Element.ALIGN_CENTER);
            table.addCell(cell);
        }
        boolean shaded = false;
        for (List<String> row : data.rows()) {
            for (String value : row) {
                PdfPCell cell = new PdfPCell(new Phrase(value, cellFont));
                cell.setPadding(4);
                if (shaded) {
                    cell.setBackgroundColor(new Color(243, 244, 246));
                }
                table.addCell(cell);
            }
            shaded = !shaded;
        }
        if (data.rows().isEmpty()) {
            PdfPCell empty = new PdfPCell(new Phrase("Sin datos para los filtros seleccionados", cellFont));
            empty.setColspan(data.headers().size());
            empty.setPadding(8);
            empty.setHorizontalAlignment(Element.ALIGN_CENTER);
            table.addCell(empty);
        }
        document.add(table);
        document.close();
        return out.toByteArray();
    }

    // ---------------------------------------------------------------- XLSX

    byte[] toXlsx(ReportData data) {
        try (XSSFWorkbook workbook = new XSSFWorkbook(); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            Sheet sheet = workbook.createSheet("Reporte");

            org.apache.poi.ss.usermodel.Font bold = workbook.createFont();
            bold.setBold(true);
            CellStyle titleStyle = workbook.createCellStyle();
            org.apache.poi.ss.usermodel.Font titleFont = workbook.createFont();
            titleFont.setBold(true);
            titleFont.setFontHeightInPoints((short) 14);
            titleStyle.setFont(titleFont);
            CellStyle headerStyle = workbook.createCellStyle();
            headerStyle.setFont(bold);
            headerStyle.setFillForegroundColor(IndexedColors.PALE_BLUE.getIndex());
            headerStyle.setFillPattern(FillPatternType.SOLID_FOREGROUND);

            int r = 0;
            Cell titleCell = sheet.createRow(r++).createCell(0);
            titleCell.setCellValue(data.title());
            titleCell.setCellStyle(titleStyle);
            sheet.createRow(r++).createCell(0).setCellValue(data.subtitle());
            for (String line : data.summary()) {
                sheet.createRow(r++).createCell(0).setCellValue(line);
            }
            r++;

            Row header = sheet.createRow(r++);
            for (int c = 0; c < data.headers().size(); c++) {
                Cell cell = header.createCell(c);
                cell.setCellValue(data.headers().get(c));
                cell.setCellStyle(headerStyle);
            }
            int[] widths = new int[data.headers().size()];
            for (int c = 0; c < widths.length; c++) {
                widths[c] = data.headers().get(c).length();
            }
            for (List<String> rowValues : data.rows()) {
                Row row = sheet.createRow(r++);
                for (int c = 0; c < rowValues.size(); c++) {
                    row.createCell(c).setCellValue(rowValues.get(c));
                    widths[c] = Math.max(widths[c], rowValues.get(c).length());
                }
            }
            // Ancho fijo calculado (autoSizeColumn requiere fuentes del sistema en el contenedor).
            for (int c = 0; c < widths.length; c++) {
                sheet.setColumnWidth(c, Math.min(60, widths[c] + 2) * 256);
            }
            workbook.write(out);
            return out.toByteArray();
        } catch (IOException ex) {
            throw new IllegalStateException("No fue posible generar la hoja de cálculo", ex);
        }
    }

    // ---------------------------------------------------------------- etiquetas

    private static String period(LocalDate from, LocalDate to) {
        if (from == null && to == null) {
            return "Periodo: todos los registros";
        }
        return "Periodo: " + (from != null ? text(from) : "inicio") + " al " + (to != null ? text(to) : "hoy");
    }

    private static String text(LocalDate date) {
        return date != null ? date.format(DateTimeFormatter.ofPattern("dd/MM/yyyy")) : "";
    }

    private static String money(double value) {
        return String.format(Locale.US, "$ %,.2f", value);
    }

    static String typeLabel(MaintenanceType type) {
        if (type == null) {
            return "";
        }
        return switch (type) {
            case PREVENTIVE -> "Preventivo";
            case PREDICTIVE -> "Predictivo";
            case CORRECTIVE -> "Correctivo";
        };
    }

    static String statusLabel(String status) {
        if (status == null) {
            return "";
        }
        return switch (status) {
            case "PLANNED" -> "Planificado";
            case "IN_PROGRESS" -> "En progreso";
            case "COMPLETED" -> "Completado";
            case "OVERDUE" -> "Vencido";
            case "CANCELLED" -> "Cancelado";
            default -> status;
        };
    }

    static String riskLabel(String level) {
        if (level == null) {
            return "-";
        }
        return switch (level) {
            case "HIGH" -> "Alto";
            case "MEDIUM" -> "Medio";
            case "LOW" -> "Bajo";
            default -> level;
        };
    }
}
