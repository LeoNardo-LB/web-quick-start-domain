package ${package}.domain.inventory;

import ${package}.kernel.DomainException;

public record Quantity(int value) {

    public Quantity {
        if (value <= 0) {
            throw new DomainException("quantity must be positive");
        }
    }
}
