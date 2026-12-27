package org.smm.archetype.domain.order;

import org.smm.archetype.domain.DomainException;

public record CustomerId(String value) {

    public CustomerId {
        if (value == null || value.isBlank()) {
            throw new DomainException("customerId is required");
        }
        value = value.strip();
        if (value.length() > 64) {
            throw new DomainException("customerId must be at most 64 characters");
        }
    }
}
