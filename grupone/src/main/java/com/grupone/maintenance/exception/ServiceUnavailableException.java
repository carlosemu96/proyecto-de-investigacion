package com.grupone.maintenance.exception;

/** Una integracion opcional (Keycloak admin, OpenAI) no esta configurada. */
public class ServiceUnavailableException extends RuntimeException {

    public ServiceUnavailableException(String message) {
        super(message);
    }
}
