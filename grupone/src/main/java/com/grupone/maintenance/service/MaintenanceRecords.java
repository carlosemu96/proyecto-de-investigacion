package com.grupone.maintenance.service;

import com.grupone.maintenance.model.MaintenanceRecord;
import com.grupone.maintenance.model.MaintenanceType;

import java.time.LocalDate;
import java.util.List;

/** Utilidades compartidas para interpretar los registros de mantenimiento. */
public final class MaintenanceRecords {

    public static final String PLANNED = "PLANNED";
    public static final String IN_PROGRESS = "IN_PROGRESS";
    public static final String COMPLETED = "COMPLETED";
    public static final String OVERDUE = "OVERDUE";
    public static final String CANCELLED = "CANCELLED";

    private MaintenanceRecords() {
    }

    /** Fecha efectiva del evento: la de cierre si existe, si no la planificada. */
    public static LocalDate eventDate(MaintenanceRecord record) {
        return record.getCompletedDate() != null ? record.getCompletedDate() : record.getPlannedDate();
    }

    public static boolean isCancelled(MaintenanceRecord record) {
        return CANCELLED.equalsIgnoreCase(record.getStatus());
    }

    public static boolean isCompleted(MaintenanceRecord record) {
        return COMPLETED.equalsIgnoreCase(record.getStatus());
    }

    /** Una falla es un mantenimiento correctivo no cancelado. */
    public static boolean isFailure(MaintenanceRecord record) {
        return record.getType() == MaintenanceType.CORRECTIVE && !isCancelled(record);
    }

    /** Duracion de la reparacion en dias (minimo 1 dia), o null si la orden no esta cerrada. */
    public static Double repairDays(MaintenanceRecord record) {
        if (!isCompleted(record) || record.getCompletedDate() == null || record.getPlannedDate() == null) {
            return null;
        }
        long days = java.time.temporal.ChronoUnit.DAYS.between(record.getPlannedDate(), record.getCompletedDate());
        return (double) Math.max(1, days);
    }

    public static boolean includesComponent(MaintenanceRecord record, String component) {
        List<String> components = record.getComponents();
        if (components == null || component == null) {
            return false;
        }
        return components.stream()
                .filter(c -> c != null)
                .anyMatch(c -> c.trim().equalsIgnoreCase(component.trim()));
    }
}
