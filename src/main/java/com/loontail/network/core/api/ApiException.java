package com.loontail.network.core.api;

/**
 * Raised when the network service returns a non-2xx response. Carries the
 * service's error code/message so the UI can react (e.g. "world is full").
 */
public class ApiException extends RuntimeException {

    private final int statusCode;
    private final String code;

    public ApiException(int statusCode, String code, String message) {
        super(message);
        this.statusCode = statusCode;
        this.code = code;
    }

    public int statusCode() {
        return statusCode;
    }

    public String code() {
        return code;
    }

    public boolean isServiceUnavailable() {
        return statusCode == 503 || statusCode == 0;
    }
}
