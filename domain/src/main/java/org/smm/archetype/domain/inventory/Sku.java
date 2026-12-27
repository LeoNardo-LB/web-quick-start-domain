package org.smm.archetype.domain.inventory;

import org.smm.archetype.domain.DomainException;

public record Sku(String value) {

    public Sku {
        if (value == null || value.isBlank()) {
            throw new DomainException("sku is required");
        }
        value = value.strip();
        if (value.length() > 64) {
            throw new DomainException("sku must be at most 64 characters");
        }
    }
}
