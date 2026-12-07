package com.grupone.maintenance.service;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * Tarea programada que recalcula las predicciones y evalua las alertas
 * diariamente (y una vez al iniciar la aplicacion), y avisa a los clientes.
 */
@Component
public class PredictiveJobs {

    private static final Logger log = LoggerFactory.getLogger(PredictiveJobs.class);

    private final PredictionService predictionService;
    private final AlertEngineService alertEngineService;
    private final CustomerNotificationService notificationService;

    public PredictiveJobs(PredictionService predictionService, AlertEngineService alertEngineService,
                          CustomerNotificationService notificationService) {
        this.predictionService = predictionService;
        this.alertEngineService = alertEngineService;
        this.notificationService = notificationService;
    }

    @Scheduled(cron = "${app.prediction.cron:0 0 6 * * *}")
    public void dailyRecalculation() {
        run();
    }

    @EventListener(ApplicationReadyEvent.class)
    public void onStartup() {
        run();
    }

    /** Recalcula predicciones y evalua alertas; devuelve las alertas creadas. */
    public int run() {
        try {
            predictionService.recalculateAll();
            int created = alertEngineService.evaluateAll();
            notifyCustomers();
            return created;
        } catch (RuntimeException ex) {
            log.warn("No fue posible recalcular las predicciones: {}", ex.getMessage());
            return 0;
        }
    }

    /** Los avisos a clientes nunca deben interrumpir el recalculo. */
    private void notifyCustomers() {
        try {
            notificationService.notifyDueMaintenance();
        } catch (RuntimeException ex) {
            log.warn("No fue posible notificar a los clientes: {}", ex.getMessage());
        }
    }

    /** Recalcula un vehiculo y evalua alertas sin interrumpir la operacion que lo origino. */
    public void runForVehicle(String vehicleId) {
        try {
            predictionService.recalculateVehicle(vehicleId);
            alertEngineService.evaluateAll();
            notifyCustomers();
        } catch (RuntimeException ex) {
            log.warn("No fue posible recalcular el vehiculo {}: {}", vehicleId, ex.getMessage());
        }
    }
}
