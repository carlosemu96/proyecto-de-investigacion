package com.grupone.maintenance.model;

/** Resultado del envio de una notificacion al cliente. */
public enum NotificationStatus {
    /** Entregado al servidor de correo. */
    SENT,
    /** Sin servidor de correo configurado: se registro el mensaje pero no se envio. */
    SIMULATED,
    /** El servidor de correo rechazo el envio (se reintenta en la siguiente evaluacion). */
    FAILED,
    /** Enlace de WhatsApp generado para que el operador lo envie. */
    MANUAL
}
