package com.grupone.maintenance.dto;

import java.time.LocalDate;
import java.util.List;

/** Consumo de repuestos de los vehiculos mas recurrentes en el taller. */
public record ConsumptionAnalysis(
        LocalDate from,
        LocalDate to,
        int topVehicles,
        int totalOrders,
        int recurrentOrders,
        double recurrentOrdersShare,
        List<VehicleUsage> vehicles,
        List<PartConsumption> parts,
        List<AbcClass> abc) {

    /** Vehiculo con su cantidad de ordenes y repuestos consumidos en el periodo. */
    public record VehicleUsage(int rank, String vehicleId, String plate, String vehicleLabel, String owner,
                               int orders, int corrective, int preventive, int partsUnits, double partsCost,
                               boolean recurrent) {
    }

    /** Entradas, salidas, rotacion y clasificacion ABC de un repuesto. */
    public record PartConsumption(String sparePartId, String sku, String name, String category, String brand,
                                  int stock, int entries, double entriesValue, int exits, double exitsValue,
                                  int consumedInOrders, int consumedByRecurrent, double recurrentShare,
                                  int vehiclesUsing, List<String> topVehicles, Double averageStock, Double rotation,
                                  Double daysOfInventory, String abcClass, double valueShare,
                                  String stockStatus, Integer eoq, int reorderPoint) {
    }

    /** Resumen de cada clase ABC (A ~80 % del valor consumido, B ~15 %, C ~5 %). */
    public record AbcClass(String abcClass, int parts, double partsShare, double value, double valueShare) {
    }
}
