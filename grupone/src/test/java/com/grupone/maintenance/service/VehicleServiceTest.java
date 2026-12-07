package com.grupone.maintenance.service;

import com.grupone.maintenance.dto.MileageReadingRequest;
import com.grupone.maintenance.model.MileageReading;
import com.grupone.maintenance.model.Vehicle;
import com.grupone.maintenance.repository.CustomerRepository;
import com.grupone.maintenance.repository.VehicleRepository;
import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** PU-02 y PU-03: placa unica y kilometraje no decreciente. */
class VehicleServiceTest {

    private static final LocalDate TODAY = LocalDate.of(2026, 6, 30);

    private final VehicleRepository repository = mock(VehicleRepository.class);
    private final PredictiveJobs jobs = mock(PredictiveJobs.class);
    private final VehicleCatalogService catalog = new VehicleCatalogService(List.of(
            new VehicleCatalogService.CatalogBrand("Toyota", List.of("Corolla", "Hilux", "Land Cruiser 70 (Machito)")),
            new VehicleCatalogService.CatalogBrand("Ford", List.of("Ranger", "F-150"))));
    private final CustomerRepository customers = mock(CustomerRepository.class);
    private final VehicleService service = new VehicleService(repository, mock(PredictionService.class), jobs,
            Clock.fixed(TODAY.atStartOfDay(ZoneId.systemDefault()).toInstant(), ZoneId.systemDefault()), catalog,
            customers);

    @Test
    void rejectsDuplicatePlates() {
        Vehicle existing = vehicle(10_000L);
        when(repository.findByPlate("AB123CD")).thenReturn(Optional.of(existing));

        assertThatThrownBy(() -> service.create(vehicle(5_000L)))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("Plate already exists");
        verify(repository, never()).save(any());
    }

    @Test
    void rejectsMileageLowerThanThePreviousReading() {
        Vehicle v = vehicle(15_000L);
        v.getMileageReadings().add(new MileageReading(TODAY.minusDays(5), 15_000L, null));
        when(repository.findById("v1")).thenReturn(Optional.of(v));

        assertThatThrownBy(() -> service.addMileageReading("v1", new MileageReadingRequest(TODAY, 14_000L), "mecanico"))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("no puede ser menor");
        verify(repository, never()).save(any());
    }

    @Test
    void validReadingUpdatesCurrentMileageAndRecalculates() {
        Vehicle v = vehicle(15_000L);
        v.getMileageReadings().add(new MileageReading(TODAY.minusDays(5), 15_000L, null));
        when(repository.findById("v1")).thenReturn(Optional.of(v));
        when(repository.save(any(Vehicle.class))).thenAnswer(inv -> inv.getArgument(0));

        Vehicle saved = service.addMileageReading("v1", new MileageReadingRequest(null, 15_400L), "mecanico");

        assertThat(saved.getCurrentMileage()).isEqualTo(15_400L);
        assertThat(saved.getMileageReadings()).hasSize(2);
        assertThat(saved.getMileageReadings().get(1).getDate()).isEqualTo(TODAY);
        verify(jobs).runForVehicle("v1");
    }

    @Test
    void createUsesCatalogSpellingForBrandAndModel() {
        Vehicle v = vehicle(1_000L);
        v.setPlate(" ab123cd ");
        v.setBrand("TOYOTA");
        v.setModel("hilux");
        when(repository.findByPlate("AB123CD")).thenReturn(Optional.empty());
        when(repository.save(any(Vehicle.class))).thenAnswer(inv -> inv.getArgument(0));

        Vehicle saved = service.create(v);

        assertThat(saved.getPlate()).isEqualTo("AB123CD");
        assertThat(saved.getBrand()).isEqualTo("Toyota");
        assertThat(saved.getModel()).isEqualTo("Hilux");
    }

    @Test
    void modelsOutsideTheCatalogAreKeptClean() {
        assertThat(catalog.canonicalModel("toyota", "  Yaris   Cross ")).isEqualTo("Yaris Cross");
        assertThat(catalog.modelsOf("ford")).containsExactly("Ranger", "F-150");
    }

    @Test
    void futureReadingsAreRejected() {
        when(repository.findById("v1")).thenReturn(Optional.of(vehicle(1_000L)));

        assertThatThrownBy(() -> service.addMileageReading("v1", new MileageReadingRequest(TODAY.plusDays(1), 2_000L), null))
                .isInstanceOf(IllegalArgumentException.class);
    }

    private static Vehicle vehicle(Long km) {
        Vehicle v = new Vehicle();
        v.setId("v1");
        v.setPlate("AB123CD");
        v.setBrand("Ford");
        v.setModel("Ranger");
        v.setYear(2021);
        v.setStatus("ACTIVE");
        v.setCurrentMileage(km);
        v.setMileageReadings(new ArrayList<>(List.of()));
        return v;
    }

    @Test
    void ownerNameIsCopiedFromTheCustomer() {
        com.grupone.maintenance.model.Customer owner = new com.grupone.maintenance.model.Customer();
        owner.setId("c1");
        owner.setName("Transporte Los Andes C.A.");
        when(customers.findById("c1")).thenReturn(java.util.Optional.of(owner));
        when(repository.save(any(Vehicle.class))).thenAnswer(inv -> inv.getArgument(0));
        Vehicle v = vehicleWithOwner("c1");

        service.create(v);

        org.assertj.core.api.Assertions.assertThat(v.getOwner()).isEqualTo("Transporte Los Andes C.A.");
    }

    @Test
    void unknownOwnerIsRejected() {
        when(customers.findById("nope")).thenReturn(java.util.Optional.empty());

        org.assertj.core.api.Assertions.assertThatThrownBy(() -> service.create(vehicleWithOwner("nope")))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("propietario");
    }

    private static Vehicle vehicleWithOwner(String ownerId) {
        Vehicle v = new Vehicle();
        v.setPlate("abc123");
        v.setBrand("Toyota");
        v.setModel("Hilux");
        v.setYear(2022);
        v.setStatus("ACTIVE");
        v.setCurrentMileage(1000L);
        v.setOwnerId(ownerId);
        return v;
    }
}
