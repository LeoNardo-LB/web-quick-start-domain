package org.smm.archetype.domain.inventory;

import org.smm.archetype.domain.DomainException;

public record Quantity(int value) {

    public Quantity {
        if (value <= 0) {
            throw new DomainException("quantity must be positive");
        }
    }
}
