package com.grupone.maintenance.service;

import com.grupone.maintenance.dto.PartPlanning;
import com.grupone.maintenance.model.InventorySettings;
import com.grupone.maintenance.model.MovementType;
import com.grupone.maintenance.model.SparePart;
import com.grupone.maintenance.model.StockMovement;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

/** EOQ clasico, punto de reorden y semaforo de inventario. */
class InventoryPlanningServiceTest {

    private static final LocalDate TODAY = LocalDate.of(2026, 6, 30);

    /** 2 unidades diarias durante 365 dias: D = 730 u/año. */
    private static List<StockMovement> steadyConsumption() {
        List<StockMovement> list = new ArrayList<>();
        for (int i = 0; i < 365; i++) {
            StockMovement m = new StockMovement();
            m.setDate(TODAY.minusDays(i));
            m.setType(MovementType.ORDER_CONSUMPTION);
            m.setQuantity(2);
            list.add(m);
        }
        return list;
    }

    private static SparePart part(int stock, int minStock, double cost) {
        SparePart p = new SparePart();
        p.setId("p1");
        p.setSku("FLT-1");
        p.setName("Filtro");
        p.setStock(stock);
        p.setMinStock(minStock);
        p.setUnitCost(cost);
        p.setLeadTimeDays(10);
        return p;
    }

    private static InventorySettings settings() {
        InventorySettings s = new InventorySettings();
        s.setOrderCost(20.0);
        s.setHoldingRate(0.25);
        s.setServiceLevel(0.95);
        s.setAnalysisDays(365);
        return s;
    }

    @Test
    void classicEoqFormula() {
        // Q* = raiz(2 x 730 x 20 / (0,25 x 8)) = raiz(14 600) = 120,8 -> 121
        PartPlanning p = InventoryPlanningService.plan(part(200, 5, 8.0), steadyConsumption(), settings(), TODAY);

        assertThat(p.annualDemand()).isCloseTo(730, within(0.5));
        assertThat(p.dailyDemand()).isCloseTo(2.0, within(0.001));
        assertThat(p.holdingCost()).isEqualTo(2.0);
        assertThat(p.eoq()).isEqualTo(121);
        assertThat(p.ordersPerYear()).isCloseTo(6.03, within(0.01));
        assertThat(p.cycleDays()).isCloseTo(60.5, within(0.1));
    }

    @Test
    void constantDemandNeedsNoSafetyStockAndReorderPointIsDemandDuringLeadTime() {
        PartPlanning p = InventoryPlanningService.plan(part(200, 5, 8.0), steadyConsumption(), settings(), TODAY);

        assertThat(p.safetyStock()).isZero();
        assertThat(p.reorderPoint()).isEqualTo(20); // 2 u/dia x 10 dias
        assertThat(p.yellowLimit()).isEqualTo(40);
        assertThat(p.status()).isEqualTo(InventoryPlanningService.GREEN);
        assertThat(p.coverageDays()).isEqualTo(100.0);
        assertThat(p.daysUntilReorder()).isEqualTo(90);
    }

    @Test
    void semaphoreChangesWithTheStock() {
        assertThat(InventoryPlanningService.plan(part(41, 5, 8.0), steadyConsumption(), settings(), TODAY).status())
                .isEqualTo(InventoryPlanningService.GREEN);
        assertThat(InventoryPlanningService.plan(part(40, 5, 8.0), steadyConsumption(), settings(), TODAY).status())
                .isEqualTo(InventoryPlanningService.YELLOW);
        PartPlanning red = InventoryPlanningService.plan(part(20, 5, 8.0), steadyConsumption(), settings(), TODAY);
        assertThat(red.status()).isEqualTo(InventoryPlanningService.RED);
        assertThat(red.suggestedOrder()).isEqualTo(121);
    }

    @Test
    void reorderPointIsNeverBelowTheMinimumStock() {
        PartPlanning p = InventoryPlanningService.plan(part(30, 30, 8.0), steadyConsumption(), settings(), TODAY);

        assertThat(p.reorderPoint()).isEqualTo(30);
        assertThat(p.status()).isEqualTo(InventoryPlanningService.RED);
    }

    @Test
    void variableDemandAddsSafetyStock() {
        List<StockMovement> list = new ArrayList<>();
        for (int i = 0; i < 365; i += 7) {
            StockMovement m = new StockMovement();
            m.setDate(TODAY.minusDays(i));
            m.setType(MovementType.ORDER_CONSUMPTION);
            m.setQuantity(14);
            list.add(m);
        }
        PartPlanning p = InventoryPlanningService.plan(part(200, 0, 8.0), list, settings(), TODAY);

        assertThat(p.safetyStock()).isGreaterThan(0);
        assertThat(p.reorderPoint()).isGreaterThan((int) Math.ceil(p.dailyDemand() * 10));
    }

    @Test
    void withoutConsumptionTheSemaphoreUsesTheMinimumStock() {
        PartPlanning red = InventoryPlanningService.plan(part(4, 4, 8.0), List.of(), settings(), TODAY);
        PartPlanning yellow = InventoryPlanningService.plan(part(6, 4, 8.0), List.of(), settings(), TODAY);
        PartPlanning green = InventoryPlanningService.plan(part(7, 4, 8.0), List.of(), settings(), TODAY);

        assertThat(red.status()).isEqualTo(InventoryPlanningService.RED);
        assertThat(yellow.status()).isEqualTo(InventoryPlanningService.YELLOW);
        assertThat(green.status()).isEqualTo(InventoryPlanningService.GREEN);
        assertThat(green.eoq()).isNull();
    }

    @Test
    void zScoreMatchesTheNormalTable() {
        assertThat(InventoryPlanningService.zScore(0.95)).isCloseTo(1.645, within(0.001));
        assertThat(InventoryPlanningService.zScore(0.99)).isCloseTo(2.326, within(0.001));
        assertThat(InventoryPlanningService.zScore(0.5)).isCloseTo(0.0, within(0.0001));
    }
}
