package org.smm.archetype.domain.inventory;

import org.smm.archetype.domain.DomainException;

/**
 * Inventory's own reference to an order. Deliberately not the order context's OrderId:
 * a bounded context does not share another context's domain type.
 */
public record OrderRef(String value) {

    public OrderRef {
        if (value == null || value.isBlank()) {
            throw new DomainException("orderRef is required");
        }
        value = value.strip();
        if (value.length() > 64) {
            throw new DomainException("orderRef must be at most 64 characters");
        }
    }
}
