package com.seaandtea.exception;

import java.util.List;

/**
 * API error with an HTTP status and a stable {@code code}.
 * The handler adds {@code code} to the existing error body.
 */
public class CodedException extends RuntimeException {

    private final int status;
    private final String code;
    private final List<String> flags;

    public CodedException(int status, String code, String message) {
        this(status, code, message, List.of());
    }

    public CodedException(int status, String code, String message, List<String> flags) {
        super(message);
        this.status = status;
        this.code = code;
        this.flags = flags == null ? List.of() : List.copyOf(flags);
    }

    public int getStatus() {
        return status;
    }

    public String getCode() {
        return code;
    }

    public List<String> getFlags() {
        return flags;
    }
}
