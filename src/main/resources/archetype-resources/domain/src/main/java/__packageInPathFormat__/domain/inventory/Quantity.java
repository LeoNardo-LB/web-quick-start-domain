package ${package}.domain.inventory;

import ${package}.kernel.DomainException;

/** 正整数库存数量；非法值在构造时抛出 DomainException。 */
public record Quantity(int value) {

    public Quantity {
        if (value <= 0) {
            throw new DomainException("quantity must be positive");
        }
    }
}
