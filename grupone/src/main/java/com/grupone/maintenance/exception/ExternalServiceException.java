package com.grupone.maintenance.exception;

/** Error al comunicarse con un servicio externo (Keycloak, OpenAI). */
public class ExternalServiceException extends RuntimeException {

    public ExternalServiceException(String message) {
        super(message);
    }

    public ExternalServiceException(String message, Throwable cause) {
        super(message, cause);
    }
}
