package com.grupone.maintenance.service;

import com.grupone.maintenance.dto.PartPlanning;
import com.grupone.maintenance.exception.ResourceNotFoundException;
import com.grupone.maintenance.model.InventorySettings;
import com.grupone.maintenance.model.MovementType;
import com.grupone.maintenance.model.SparePart;
import com.grupone.maintenance.model.StockMovement;
import com.grupone.maintenance.repository.SparePartRepository;
import com.grupone.maintenance.repository.StockMovementRepository;
import org.springframework.stereotype.Service;

import java.time.Clock;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.stream.Collectors;

/**
 * Modelo de inventario EOQ clasico (Harris-Wilson) con reposicion
 * instantanea, punto de reorden y semaforo.
 *
 * <pre>
 *   d   = consumo en ordenes / dias analizados          (demanda diaria)
 *   D   = d x 365                                       (demanda anual)
 *   H   = i x C                                         (costo anual de mantener una unidad)
 *   Q*  = raiz(2 x D x S / H)                           (lote economico)
 *   N   = D / Q*      T = 365 / N                       (pedidos al año y dias entre pedidos)
 *   SS  = z x sigma_d x raiz(L)                         (stock de seguridad)
 *   ROP = d x L + SS                                    (punto de reorden; minimo: stock minimo)
 *   CT  = (D / Q*) x S + (Q* / 2 + SS) x H              (costo anual de inventario)
 * </pre>
 *
 * Semaforo: <b>rojo</b> si el stock esta en el punto de reorden o por debajo
 * (pedir ya); <b>amarillo</b> si llegara al punto de reorden dentro de un tiempo
 * de entrega (stock &le; ROP + d x L: preparar el pedido); <b>verde</b> en otro caso.
 */
@Service
public class InventoryPlanningService {

    public static final String RED = "RED";
    public static final String YELLOW = "YELLOW";
    public static final String GREEN = "GREEN";

    private final SparePartRepository sparePartRepository;
    private final StockMovementRepository movementRepository;
    private final InventorySettingsService settingsService;
    private final Clock clock;

    public InventoryPlanningService(SparePartRepository sparePartRepository,
                                    StockMovementRepository movementRepository,
                                    InventorySettingsService settingsService,
                                    Clock clock) {
        this.sparePartRepository = sparePartRepository;
        this.movementRepository = movementRepository;
        this.settingsService = settingsService;
        this.clock = clock;
    }

    /** Planificacion de todos los repuestos, de lo mas urgente a lo menos urgente. */
    public List<PartPlanning> planAll() {
        InventorySettings settings = settingsService.get();
        LocalDate today = LocalDate.now(clock);
        Map<String, List<StockMovement>> movements = movementRepository.findAll().stream()
                .filter(m -> m.getSparePartId() != null)
                .collect(Collectors.groupingBy(StockMovement::getSparePartId));
        return sparePartRepository.findAll().stream()
                .map(p -> plan(p, movements.getOrDefault(p.getId(), List.of()), settings, today))
                .sorted(URGENCY)
                .toList();
    }

    public PartPlanning plan(String sparePartId) {
        SparePart part = sparePartRepository.findById(sparePartId)
                .orElseThrow(() -> new ResourceNotFoundException("Spare part not found: " + sparePartId));
        return plan(part, movementRepository.findBySparePartIdOrderByCreatedAtAsc(sparePartId),
                settingsService.get(), LocalDate.now(clock));
    }

    static final Comparator<PartPlanning> URGENCY = Comparator
            .comparingInt((PartPlanning p) -> switch (p.status()) {
                case RED -> 0;
                case YELLOW -> 1;
                default -> 2;
            })
            .thenComparing(p -> p.coverageDays() == null ? Double.MAX_VALUE : p.coverageDays())
            .thenComparing(PartPlanning::name, Comparator.nullsLast(Comparator.naturalOrder()));

    /** Calculo del modelo para un repuesto (sin acceso a la base de datos). */
    static PartPlanning plan(SparePart part, List<StockMovement> movements, InventorySettings s, LocalDate today) {
        int stock = part.getStock() != null ? part.getStock() : 0;
        int minStock = part.getMinStock() != null ? part.getMinStock() : 0;
        double unitCost = part.getUnitCost() != null ? part.getUnitCost() : 0;
        int lead = part.getLeadTimeDays() != null ? part.getLeadTimeDays() : s.getDefaultLeadTimeDays();
        double orderCost = s.getOrderCost();
        double holdingCost = s.getHoldingRate() * unitCost;

        // Ventana de analisis: los ultimos N dias o desde el primer movimiento si es mas reciente.
        LocalDate windowStart = today.minusDays(s.getAnalysisDays() - 1L);
        LocalDate firstMovement = movements.stream().map(StockMovement::getDate).filter(Objects::nonNull)
                .min(Comparator.naturalOrder()).orElse(today);
        if (firstMovement.isAfter(windowStart)) {
            windowStart = firstMovement;
        }
        int days = (int) Math.max(30, ChronoUnit.DAYS.between(windowStart, today) + 1);

        // Demanda = consumo en ordenes menos devoluciones de ordenes, por dia.
        double[] daily = new double[days];
        int consumed = 0;
        for (StockMovement m : movements) {
            if (m.getDate() == null || m.getDate().isBefore(windowStart) || m.getDate().isAfter(today)) {
                continue;
            }
            int sign = m.getType() == MovementType.ORDER_CONSUMPTION ? 1 : m.getType() == MovementType.ORDER_RETURN ? -1 : 0;
            if (sign == 0) {
                continue;
            }
            int idx = (int) ChronoUnit.DAYS.between(windowStart, m.getDate());
            if (idx >= 0 && idx < days) {
                daily[idx] += sign * m.getQuantity();
                consumed += sign * m.getQuantity();
            }
        }
        consumed = Math.max(0, consumed);
        double d = (double) consumed / days;
        double annual = d * 365;
        double mean = d;
        double variance = 0;
        for (double v : daily) {
            variance += (v - mean) * (v - mean);
        }
        double sigma = days > 1 ? Math.sqrt(variance / (days - 1)) : 0;
        boolean hasDemand = consumed > 0;

        Integer eoq = null;
        Double orders = null;
        Double cycle = null;
        Double orderingCost = null;
        Double holding = null;
        Double total = null;
        int safety = 0;
        int rop;
        int yellow;
        if (hasDemand) {
            double z = zScore(s.getServiceLevel());
            safety = (int) Math.ceil(z * sigma * Math.sqrt(lead));
            rop = Math.max((int) Math.ceil(d * lead + safety), minStock);
            yellow = rop + Math.max(1, (int) Math.ceil(d * lead));
            if (holdingCost > 0) {
                double q = Math.sqrt(2 * annual * orderCost / holdingCost);
                eoq = Math.max(1, (int) Math.ceil(q));
                orders = round(annual / eoq);
                cycle = round(eoq / d);
                orderingCost = round(annual / eoq * orderCost);
                holding = round((eoq / 2.0 + safety) * holdingCost);
                total = round(orderingCost + holding);
            }
        } else {
            // Sin consumo registrado el semaforo se basa en el stock minimo definido.
            rop = minStock;
            yellow = minStock + Math.max(1, (int) Math.ceil(minStock * 0.5));
        }

        String status = stock <= rop ? RED : stock <= yellow ? YELLOW : GREEN;
        Double coverage = hasDemand ? round(stock / d) : null;
        Integer untilReorder = hasDemand ? (int) Math.max(0, Math.floor((stock - rop) / d)) : null;
        LocalDate reorderDate = untilReorder != null ? today.plusDays(untilReorder) : null;
        int suggested = eoq != null ? eoq : Math.max(1, 2 * Math.max(minStock, 1) - stock);
        if (eoq != null && stock + eoq <= rop) {
            // Con el lote economico no se sale de la zona roja: se completa hasta el punto de reorden.
            suggested = rop - stock + eoq;
        }

        String label = switch (status) {
            case RED -> "Pedir ya";
            case YELLOW -> "Preparar pedido";
            default -> "Stock suficiente";
        };
        String recommendation = recommendation(status, stock, rop, yellow, suggested, coverage, untilReorder,
                hasDemand, lead);

        return new PartPlanning(part.getId(), part.getSku(), part.getName(), part.getCategory(), part.getBrand(),
                stock, minStock, round(unitCost), hasDemand, consumed, days, round(annual), round4(d), round4(sigma),
                lead, round(orderCost), round(holdingCost), eoq, orders, cycle, safety, rop, yellow, coverage,
                untilReorder, reorderDate, orderingCost, holding, total, suggested, status, label, recommendation);
    }

    private static String recommendation(String status, int stock, int rop, int yellow, int suggested, Double coverage,
                                         Integer untilReorder, boolean hasDemand, int lead) {
        if (RED.equals(status)) {
            return stock == 0
                    ? "Sin existencia: pedir " + suggested + " u. de inmediato."
                    : "En el punto de reorden (" + rop + " u.): pedir " + suggested + " u. ahora"
                    + (coverage != null ? "; alcanza para " + Math.round(coverage) + " días." : ".");
        }
        if (YELLOW.equals(status)) {
            return "Llegará al punto de reorden en " + (untilReorder != null ? untilReorder + " días" : "poco tiempo")
                    + ": prepare un pedido de " + suggested + " u. (entrega " + lead + " días).";
        }
        if (!hasDemand) {
            return "Sin consumo en el periodo analizado; stock por encima del mínimo.";
        }
        return "Stock suficiente para " + Math.round(coverage) + " días; reordenar al llegar a " + rop + " u.";
    }

    /** Inversa de la normal estandar (aproximacion de Acklam, error &lt; 1e-9). */
    static double zScore(double p) {
        double[] a = {-3.969683028665376e+01, 2.209460984245205e+02, -2.759285104469687e+02,
                1.383577518672690e+02, -3.066479806614716e+01, 2.506628277459239e+00};
        double[] b = {-5.447609879822406e+01, 1.615858368580409e+02, -1.556989798598866e+02,
                6.680131188771972e+01, -1.328068155288572e+01};
        double[] c = {-7.784894002430293e-03, -3.223964580411365e-01, -2.400758277161838e+00,
                -2.549732539343734e+00, 4.374664141464968e+00, 2.938163982698783e+00};
        double[] e = {7.784695709041462e-03, 3.224671290700398e-01, 2.445134137142996e+00, 3.754408661907416e+00};
        double pLow = 0.02425;
        if (p <= 0) {
            return 0;
        }
        if (p < pLow) {
            double q = Math.sqrt(-2 * Math.log(p));
            return (((((c[0] * q + c[1]) * q + c[2]) * q + c[3]) * q + c[4]) * q + c[5])
                    / ((((e[0] * q + e[1]) * q + e[2]) * q + e[3]) * q + 1);
        }
        if (p <= 1 - pLow) {
            double q = p - 0.5;
            double r = q * q;
            return (((((a[0] * r + a[1]) * r + a[2]) * r + a[3]) * r + a[4]) * r + a[5]) * q
                    / (((((b[0] * r + b[1]) * r + b[2]) * r + b[3]) * r + b[4]) * r + 1);
        }
        double q = Math.sqrt(-2 * Math.log(1 - p));
        return -(((((c[0] * q + c[1]) * q + c[2]) * q + c[3]) * q + c[4]) * q + c[5])
                / ((((e[0] * q + e[1]) * q + e[2]) * q + e[3]) * q + 1);
    }

    private static double round(double v) {
        return Math.round(v * 100.0) / 100.0;
    }

    private static double round4(double v) {
        return Math.round(v * 10000.0) / 10000.0;
    }
}
