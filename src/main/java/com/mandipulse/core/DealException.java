package com.mandipulse.core;

import java.util.List;

/** A problem the user can fix: bad input (400), unknown deal (404) or a stale version (409). */
public class DealException extends RuntimeException {
    public final int status;
    public final List<String> errors;

    public DealException(int status, List<String> errors) {
        super(String.join("; ", errors));
        this.status = status;
        this.errors = List.copyOf(errors);
    }

    public DealException(int status, String error) {
        this(status, List.of(error));
    }
}
