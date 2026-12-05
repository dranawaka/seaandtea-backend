package com.seaandtea.exception;

import java.util.List;

public class ConflictException extends IllegalStateException {

    private final List<String> conflicts;

    public ConflictException(String message) {
        this(message, List.of());
    }

    public ConflictException(String message, List<String> conflicts) {
        super(message);
        this.conflicts = conflicts == null ? List.of() : List.copyOf(conflicts);
    }

    public List<String> getConflicts() {
        return conflicts;
    }
}
