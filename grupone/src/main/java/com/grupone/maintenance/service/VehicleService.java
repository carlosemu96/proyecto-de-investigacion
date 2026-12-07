package com.grupone.maintenance.service;

import com.grupone.maintenance.dto.MileageReadingRequest;
import com.grupone.maintenance.exception.ResourceNotFoundException;
import com.grupone.maintenance.model.Customer;
import com.grupone.maintenance.model.MileageReading;
import com.grupone.maintenance.model.Vehicle;
import com.grupone.maintenance.repository.CustomerRepository;
import com.grupone.maintenance.repository.VehicleRepository;
import org.springframework.stereotype.Service;

import java.time.Clock;
import java.time.LocalDate;
import java.util.Comparator;
import java.util.List;

@Service
public class VehicleService {

    private final VehicleRepository vehicleRepository;
    private final PredictionService predictionService;
    private final PredictiveJobs predictiveJobs;
    private final Clock clock;
    private final VehicleCatalogService catalogService;
    private final CustomerRepository customerRepository;

    public VehicleService(VehicleRepository vehicleRepository,
                          PredictionService predictionService,
                          PredictiveJobs predictiveJobs,
                          Clock clock,
                          VehicleCatalogService catalogService,
                          CustomerRepository customerRepository) {
        this.vehicleRepository = vehicleRepository;
        this.predictionService = predictionService;
        this.predictiveJobs = predictiveJobs;
        this.clock = clock;
        this.catalogService = catalogService;
        this.customerRepository = customerRepository;
    }

    /**
     * Patente en mayusculas; marca y modelo con la escritura oficial del catalogo.
     * Si tiene cliente propietario, el campo owner toma su nombre.
     */
    private void standardize(Vehicle vehicle) {
        vehicle.setPlate(vehicle.getPlate().trim().toUpperCase(java.util.Locale.ROOT));
        vehicle.setBrand(catalogService.canonicalBrand(vehicle.getBrand()));
        vehicle.setModel(catalogService.canonicalModel(vehicle.getBrand(), vehicle.getModel()));
        if (vehicle.getOwnerId() != null && vehicle.getOwnerId().isBlank()) {
            vehicle.setOwnerId(null);
        }
        if (vehicle.getOwnerId() != null) {
            Customer owner = customerRepository.findById(vehicle.getOwnerId())
                    .orElseThrow(() -> new IllegalArgumentException("El cliente propietario no existe: " + vehicle.getOwnerId()));
            vehicle.setOwner(owner.getName());
        }
    }

    public List<Vehicle> findAll() {
        return vehicleRepository.findAll();
    }

    public Vehicle findById(String id) {
        return vehicleRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Vehicle not found: " + id));
    }

    public Vehicle create(Vehicle vehicle) {
        standardize(vehicle);
        vehicleRepository.findByPlate(vehicle.getPlate()).ifPresent(existing -> {
            throw new IllegalArgumentException("Plate already exists: " + vehicle.getPlate());
        });
        vehicle.setId(null);
        vehicle.getMileageReadings().clear();
        if (vehicle.getCurrentMileage() != null) {
            vehicle.getMileageReadings().add(new MileageReading(LocalDate.now(clock), vehicle.getCurrentMileage(), null));
        }
        Vehicle saved = vehicleRepository.save(vehicle);
        predictiveJobs.runForVehicle(saved.getId());
        return saved;
    }

    public Vehicle update(String id, Vehicle updated) {
        Vehicle existing = findById(id);
        standardize(updated);
        String plate = updated.getPlate();
        if (!existing.getPlate().equalsIgnoreCase(plate)) {
            vehicleRepository.findByPlate(plate).ifPresent(conflict -> {
                throw new IllegalArgumentException("Plate already exists: " + plate);
            });
        }

        Long previousMileage = existing.getCurrentMileage();
        existing.setPlate(plate);
        existing.setBrand(updated.getBrand());
        existing.setModel(updated.getModel());
        existing.setYear(updated.getYear());
        existing.setCurrentMileage(updated.getCurrentMileage());
        existing.setStatus(updated.getStatus());
        existing.setFuelType(updated.getFuelType());
        existing.setOwner(updated.getOwner());
        existing.setOwnerId(updated.getOwnerId());
        if (updated.getCurrentMileage() != null
                && (previousMileage == null || updated.getCurrentMileage() > previousMileage)) {
            existing.getMileageReadings().add(new MileageReading(LocalDate.now(clock), updated.getCurrentMileage(), null));
        }
        Vehicle saved = vehicleRepository.save(existing);
        predictiveJobs.runForVehicle(saved.getId());
        return saved;
    }

    public void delete(String id) {
        Vehicle existing = findById(id);
        vehicleRepository.delete(existing);
        predictionService.deleteForVehicle(id);
    }

    public List<MileageReading> getMileageReadings(String id) {
        return findById(id).getMileageReadings().stream()
                .sorted(Comparator.comparing(MileageReading::getDate, Comparator.nullsFirst(Comparator.naturalOrder())))
                .toList();
    }

    /**
     * Registra una lectura del odometro (HU-04). La serie debe ser no decreciente:
     * la lectura no puede ser menor que la anterior ni mayor que una posterior.
     */
    public Vehicle addMileageReading(String id, MileageReadingRequest request, String username) {
        Vehicle vehicle = findById(id);
        LocalDate today = LocalDate.now(clock);
        LocalDate date = request.date() != null ? request.date() : today;
        if (date.isAfter(today)) {
            throw new IllegalArgumentException("La fecha de la lectura no puede ser futura");
        }
        long mileage = request.mileage();

        List<MileageReading> readings = vehicle.getMileageReadings();
        long previousMax = readings.stream()
                .filter(r -> r.getDate() != null && r.getMileage() != null && !r.getDate().isAfter(date))
                .mapToLong(MileageReading::getMileage)
                .max()
                .orElse(0);
        long nextMin = readings.stream()
                .filter(r -> r.getDate() != null && r.getMileage() != null && r.getDate().isAfter(date))
                .mapToLong(MileageReading::getMileage)
                .min()
                .orElse(Long.MAX_VALUE);
        if (mileage < previousMax) {
            throw new IllegalArgumentException("La nueva lectura (" + mileage
                    + " km) no puede ser menor que la anterior (" + previousMax + " km)");
        }
        if (mileage > nextMin) {
            throw new IllegalArgumentException("La lectura no puede ser mayor que una lectura posterior (" + nextMin + " km)");
        }

        readings.add(new MileageReading(date, mileage, username));
        readings.sort(Comparator.comparing(MileageReading::getDate, Comparator.nullsFirst(Comparator.naturalOrder())));
        long latest = Math.max(mileage, previousMax);
        if (vehicle.getCurrentMileage() == null || latest > vehicle.getCurrentMileage()) {
            vehicle.setCurrentMileage(latest);
        }
        Vehicle saved = vehicleRepository.save(vehicle);
        predictiveJobs.runForVehicle(id);
        return saved;
    }

    /** Actualiza el kilometraje a partir de una orden de mantenimiento cerrada. */
    public void registerServiceMileage(String vehicleId, LocalDate date, Long mileage, String username) {
        if (mileage == null || mileage <= 0) {
            return;
        }
        Vehicle vehicle = findById(vehicleId);
        if (vehicle.getCurrentMileage() == null || mileage > vehicle.getCurrentMileage()) {
            vehicle.setCurrentMileage(mileage);
            vehicle.getMileageReadings().add(new MileageReading(date != null ? date : LocalDate.now(clock), mileage, username));
            vehicleRepository.save(vehicle);
        }
    }
}
