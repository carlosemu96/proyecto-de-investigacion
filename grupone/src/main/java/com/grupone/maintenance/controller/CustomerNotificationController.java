package com.grupone.maintenance.controller;

import com.grupone.maintenance.model.CustomerNotification;
import com.grupone.maintenance.model.NotificationChannel;
import com.grupone.maintenance.model.NotificationStatus;
import com.grupone.maintenance.service.CustomerNotificationService;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;

/** Avisos de mantenimiento a los clientes propietarios (correo y WhatsApp). */
@RestController
@RequestMapping("/api/v1/notifications")
public class CustomerNotificationController {

    private final CustomerNotificationService notificationService;

    public CustomerNotificationController(CustomerNotificationService notificationService) {
        this.notificationService = notificationService;
    }

    @GetMapping
    public List<CustomerNotification> getAll(@RequestParam(required = false) String customerId,
                                             @RequestParam(required = false) String vehicleId,
                                             @RequestParam(required = false) NotificationStatus status,
                                             @RequestParam(required = false) NotificationChannel channel,
                                             @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
                                             @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to) {
        return notificationService.findAll(customerId, vehicleId, status, channel, from, to);
    }

    /** Indica si hay servidor de correo configurado (si no, los avisos quedan como simulados). */
    @GetMapping("/status")
    public Map<String, Object> status() {
        return Map.of("mailConfigured", notificationService.isMailConfigured());
    }

    /** Ejecuta ahora la revision automatica de avisos pendientes. */
    @PostMapping("/run")
    public CustomerNotificationService.RunSummary run() {
        return notificationService.notifyDueMaintenance();
    }

    /** Envia el correo del vehiculo a su propietario aunque ya se haya avisado. */
    @PostMapping("/vehicles/{vehicleId}/email")
    public CustomerNotification sendEmail(@PathVariable String vehicleId, @AuthenticationPrincipal Jwt jwt) {
        return notificationService.sendEmailNow(vehicleId, CurrentUser.username(jwt));
    }

    /** Devuelve el enlace de WhatsApp con el mensaje redactado para el propietario. */
    @PostMapping("/vehicles/{vehicleId}/whatsapp")
    public CustomerNotificationService.WhatsappMessage whatsapp(@PathVariable String vehicleId,
                                                                @AuthenticationPrincipal Jwt jwt) {
        return notificationService.whatsapp(vehicleId, CurrentUser.username(jwt));
    }
}
