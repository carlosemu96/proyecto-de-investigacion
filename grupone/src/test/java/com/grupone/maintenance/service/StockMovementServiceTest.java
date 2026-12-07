package com.grupone.maintenance.service;

import com.grupone.maintenance.dto.KardexResponse;
import com.grupone.maintenance.model.MovementType;
import com.grupone.maintenance.model.SparePart;
import com.grupone.maintenance.model.StockMovement;
import com.grupone.maintenance.repository.SparePartRepository;
import com.grupone.maintenance.repository.StockMovementRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/** Kardex con costo promedio ponderado: saldos, valorizacion y validaciones. */
class StockMovementServiceTest {

    private static final LocalDate TODAY = LocalDate.of(2026, 6, 30);

    private final StockMovementRepository movementRepository = mock(StockMovementRepository.class);
    private final SparePartRepository sparePartRepository = mock(SparePartRepository.class);
    private final StockMovementService service = new StockMovementService(movementRepository, sparePartRepository,
            Clock.fixed(TODAY.atStartOfDay(ZoneId.systemDefault()).toInstant(), ZoneId.systemDefault()));

    private final List<StockMovement> store = new ArrayList<>();
    private SparePart part;

    @BeforeEach
    void setUp() {
        part = new SparePart();
        part.setId("p1");
        part.setSku("FLT-001");
        part.setName("Filtro de aceite");
        part.setStock(0);
        part.setUnitCost(0.0);
        when(sparePartRepository.findById("p1")).thenReturn(Optional.of(part));
        when(sparePartRepository.save(any(SparePart.class))).thenAnswer(inv -> inv.getArgument(0));
        when(movementRepository.save(any(StockMovement.class))).thenAnswer(inv -> {
            store.add(inv.getArgument(0));
            return inv.getArgument(0);
        });
        when(movementRepository.findFirstBySparePartIdOrderByCreatedAtDesc(anyString()))
                .thenAnswer(inv -> store.stream().max(Comparator.comparing(StockMovement::getCreatedAt)));
        when(movementRepository.findBySparePartIdOrderByCreatedAtAsc("p1"))
                .thenAnswer(inv -> store.stream().sorted(Comparator.comparing(StockMovement::getCreatedAt)).toList());
    }

    @Test
    void purchasesRecalculateTheWeightedAverageCost() {
        service.register("p1", movement(MovementType.PURCHASE, 10, 8.0, TODAY.minusDays(10)));
        StockMovement second = service.register("p1", movement(MovementType.PURCHASE, 10, 10.0, TODAY.minusDays(5)));

        assertThat(second.getBalanceQuantity()).isEqualTo(20);
        assertThat(second.getAverageCost()).isEqualTo(9.0);
        assertThat(second.getBalanceValue()).isEqualTo(180.0);
        assertThat(part.getStock()).isEqualTo(20);
        assertThat(part.getUnitCost()).isEqualTo(9.0);
    }

    @Test
    void outputsAreValuedAtTheAverageAndKeepIt() {
        service.register("p1", movement(MovementType.PURCHASE, 10, 8.0, TODAY.minusDays(10)));
        service.register("p1", movement(MovementType.PURCHASE, 10, 10.0, TODAY.minusDays(5)));
        StockMovement out = service.register("p1", movement(MovementType.ORDER_CONSUMPTION, 4, null, TODAY));

        assertThat(out.getUnitCost()).isEqualTo(9.0);
        assertThat(out.getTotalCost()).isEqualTo(36.0);
        assertThat(out.getBalanceQuantity()).isEqualTo(16);
        assertThat(out.getAverageCost()).isEqualTo(9.0);
        assertThat(out.getBalanceValue()).isEqualTo(144.0);
    }

    @Test
    void outputsCannotExceedTheAvailableStock() {
        service.register("p1", movement(MovementType.PURCHASE, 3, 5.0, TODAY));

        assertThatThrownBy(() -> service.register("p1", movement(MovementType.SUPPLIER_RETURN, 5, null, TODAY)))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("Stock insuficiente");
    }

    @Test
    void manualMovementsCannotBreakTheChronologicalOrder() {
        service.register("p1", movement(MovementType.PURCHASE, 3, 5.0, TODAY.minusDays(2)));

        assertThatThrownBy(() -> service.register("p1", movement(MovementType.ADJUSTMENT_IN, 1, null, TODAY.minusDays(5))))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("anterior");
        assertThatThrownBy(() -> service.register("p1", movement(MovementType.ADJUSTMENT_IN, 1, null, TODAY.plusDays(1))))
                .hasMessageContaining("futura");
    }

    @Test
    void purchasesRequireAUnitCost() {
        assertThatThrownBy(() -> service.register("p1", movement(MovementType.PURCHASE, 3, null, TODAY)))
                .hasMessageContaining("costo unitario");
    }

    @Test
    void kardexReportsOpeningBalanceTotalsAndClosingBalance() {
        service.register("p1", movement(MovementType.PURCHASE, 10, 8.0, TODAY.minusDays(20)));
        service.register("p1", movement(MovementType.PURCHASE, 10, 10.0, TODAY.minusDays(5)));
        service.register("p1", movement(MovementType.ORDER_CONSUMPTION, 4, null, TODAY.minusDays(2)));

        KardexResponse k = service.kardex("p1", TODAY.minusDays(10), TODAY);

        assertThat(k.openingQuantity()).isEqualTo(10);
        assertThat(k.openingValue()).isEqualTo(80.0);
        assertThat(k.totalIn()).isEqualTo(10);
        assertThat(k.totalOut()).isEqualTo(4);
        assertThat(k.closingQuantity()).isEqualTo(16);
        assertThat(k.closingValue()).isEqualTo(144.0);
        assertThat(k.movements()).hasSize(2);
    }

    private static StockMovementService.Movement movement(MovementType type, int qty, Double cost, LocalDate date) {
        return new StockMovementService.Movement(type, qty, cost, date, null, null, null, null, "tester");
    }
}
