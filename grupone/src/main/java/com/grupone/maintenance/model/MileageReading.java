package com.grupone.maintenance.model;

import java.time.LocalDate;

/** Lectura del odometro registrada en una fecha (documento incrustado en Vehicle). */
public class MileageReading {

    private LocalDate date;

    private Long mileage;

    private String registeredBy;

    public MileageReading() {
    }

    public MileageReading(LocalDate date, Long mileage, String registeredBy) {
        this.date = date;
        this.mileage = mileage;
        this.registeredBy = registeredBy;
    }

    public LocalDate getDate() {
        return date;
    }

    public void setDate(LocalDate date) {
        this.date = date;
    }

    public Long getMileage() {
        return mileage;
    }

    public void setMileage(Long mileage) {
        this.mileage = mileage;
    }

    public String getRegisteredBy() {
        return registeredBy;
    }

    public void setRegisteredBy(String registeredBy) {
        this.registeredBy = registeredBy;
    }
}
