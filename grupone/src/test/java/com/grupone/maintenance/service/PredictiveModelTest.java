package com.grupone.maintenance.service;

import com.grupone.maintenance.model.RiskLevel;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

/** PU-05: calculo de la tasa de uso y formulas del modelo predictivo. */
class PredictiveModelTest {

    private static final LocalDate D0 = LocalDate.of(2026, 1, 1);

    @Test
    void usageRateIsTheLeastSquaresSlopeOfAKnownSeries() {
        Double u = PredictiveModel.usageRate(List.of(
                new PredictiveModel.DataPoint(D0.plusDays(20), 11_000),
                new PredictiveModel.DataPoint(D0, 10_000),
                new PredictiveModel.DataPoint(D0.plusDays(10), 10_500)));

        assertThat(u).isCloseTo(50.0, within(0.0001));
    }

    @Test
    void usageRateIsNullWithInsufficientData() {
        assertThat(PredictiveModel.usageRate(List.of(new PredictiveModel.DataPoint(D0, 1000)))).isNull();
        assertThat(PredictiveModel.usageRate(List.of(
                new PredictiveModel.DataPoint(D0, 1000),
                new PredictiveModel.DataPoint(D0, 1200)))).isNull();
    }

    @Test
    void daysRemainingTakesTheMinimumOfKmAndTimeCriteria() {
        assertThat(PredictiveModel.daysRemaining(1000, 50.0, 90)).isEqualTo(20);
        assertThat(PredictiveModel.daysRemaining(10_000, 50.0, 90)).isEqualTo(90);
        assertThat(PredictiveModel.daysRemaining(1000, null, 45)).isEqualTo(45);
        assertThat(PredictiveModel.daysRemaining(-500, 50.0, 30)).isEqualTo(-10);
    }

    @Test
    void intervalConsumedUsesTheMostAdvancedCriterionAndIsBounded() {
        assertThat(PredictiveModel.intervalConsumed(4000, 5000, 30, 180)).isCloseTo(0.8, within(0.0001));
        assertThat(PredictiveModel.intervalConsumed(1000, 5000, 171, 180)).isCloseTo(0.95, within(0.0001));
        assertThat(PredictiveModel.intervalConsumed(9000, 5000, 10, 180)).isEqualTo(1.0);
    }

    @Test
    void riskIndexIsWeightedAndClassifiedWithThresholds() {
        double ir = PredictiveModel.riskIndex(0.9, 0.5, 0.7, 0.3);

        assertThat(ir).isCloseTo(0.78, within(0.0001));
        assertThat(PredictiveModel.classify(ir, 0.60, 0.85)).isEqualTo(RiskLevel.MEDIUM);
        assertThat(PredictiveModel.classify(0.59, 0.60, 0.85)).isEqualTo(RiskLevel.LOW);
        assertThat(PredictiveModel.classify(0.85, 0.60, 0.85)).isEqualTo(RiskLevel.HIGH);
    }

    @Test
    void mtbfAndAvailabilityMatchManualCalculation() {
        double mtbf = PredictiveModel.mtbf(180, 3);
        assertThat(mtbf).isEqualTo(60.0);
        assertThat(PredictiveModel.availability(mtbf, 2)).isCloseTo(96.774, within(0.001));
        assertThat(PredictiveModel.mtbf(180, 0)).isEqualTo(180.0);
        assertThat(PredictiveModel.availability(0, 0)).isEqualTo(100.0);
    }
}
