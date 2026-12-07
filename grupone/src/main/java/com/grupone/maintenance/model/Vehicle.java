package com.grupone.maintenance.model;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.PositiveOrZero;
import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.index.Indexed;
import org.springframework.data.mongodb.core.mapping.Document;

import java.util.ArrayList;
import java.util.List;

@Document(collection = "vehicles")
public class Vehicle {

    @Id
    private String id;

    @NotBlank
    @Indexed(unique = true)
    private String plate;

    @NotBlank
    private String brand;

    @NotBlank
    private String model;

    @NotNull
    private Integer year;

    @PositiveOrZero
    private Long currentMileage;

    @NotBlank
    private String status;

    /** Tipo de combustible (opcional): GASOLINA, DIESEL, GAS, ELECTRICO. */
    private String fuelType;

    /** Nombre del propietario o unidad asignada (se completa con el cliente si hay ownerId). */
    private String owner;

    /** Cliente propietario (coleccion customers); se usa para notificarle el mantenimiento. */
    private String ownerId;

    /** Serie historica de lecturas del odometro (HU-04). */
    private List<MileageReading> mileageReadings = new ArrayList<>();

    public String getId() {
        return id;
    }

    public void setId(String id) {
        this.id = id;
    }

    public String getPlate() {
        return plate;
    }

    public void setPlate(String plate) {
        this.plate = plate;
    }

    public String getBrand() {
        return brand;
    }

    public void setBrand(String brand) {
        this.brand = brand;
    }

    public String getModel() {
        return model;
    }

    public void setModel(String model) {
        this.model = model;
    }

    public Integer getYear() {
        return year;
    }

    public void setYear(Integer year) {
        this.year = year;
    }

    public Long getCurrentMileage() {
        return currentMileage;
    }

    public void setCurrentMileage(Long currentMileage) {
        this.currentMileage = currentMileage;
    }

    public String getStatus() {
        return status;
    }

    public void setStatus(String status) {
        this.status = status;
    }

    public String getFuelType() {
        return fuelType;
    }

    public void setFuelType(String fuelType) {
        this.fuelType = fuelType;
    }

    public String getOwnerId() {
        return ownerId;
    }

    public void setOwnerId(String ownerId) {
        this.ownerId = ownerId;
    }

    public String getOwner() {
        return owner;
    }

    public void setOwner(String owner) {
        this.owner = owner;
    }

    public List<MileageReading> getMileageReadings() {
        if (mileageReadings == null) {
            mileageReadings = new ArrayList<>();
        }
        return mileageReadings;
    }

    public void setMileageReadings(List<MileageReading> mileageReadings) {
        this.mileageReadings = mileageReadings;
    }
}
