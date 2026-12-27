package org.smm.archetype.domain;

/** A business rule was violated. Adapter layers may translate this to a 4xx response. */
public class DomainException extends RuntimeException {

    public DomainException(String message) {
        super(message);
    }
}
