package org.smm.archetype.domain.inventory;

import java.util.Objects;
import org.smm.archetype.domain.DomainException;

/** Stock aggregate: onHand is what exists, reserved is what checkout has claimed. */
public final class Stock {

    private final Sku sku;
    private int onHand;
    private int reserved;

    private Stock(Sku sku, int onHand, int reserved) {
        this.sku = Objects.requireNonNull(sku, "sku");
        if (onHand < 0 || reserved < 0 || reserved > onHand) {
            throw new DomainException("invalid stock state: onHand=" + onHand + ", reserved=" + reserved);
        }
        this.onHand = onHand;
        this.reserved = reserved;
    }

    public static Stock of(Sku sku, int onHand) {
        return new Stock(sku, onHand, 0);
    }

    public static Stock restore(Sku sku, int onHand, int reserved) {
        return new Stock(sku, onHand, reserved);
    }

    public void reserve(Quantity quantity) {
        int wanted = quantity.value();
        if (wanted > available()) {
            throw new DomainException("insufficient stock for " + sku.value()
                    + ": available=" + available() + ", requested=" + wanted);
        }
        reserved += wanted;
    }

    public void confirm(Quantity quantity) {
        int quantityValue = quantity.value();
        if (quantityValue > reserved) {
            throw new DomainException("cannot confirm more than reserved: reserved=" + reserved
                    + ", requested=" + quantityValue);
        }
        reserved -= quantityValue;
        onHand -= quantityValue;
    }

    public void release(Quantity quantity) {
        int quantityValue = quantity.value();
        if (quantityValue > reserved) {
            throw new DomainException("cannot release more than reserved: reserved=" + reserved
                    + ", requested=" + quantityValue);
        }
        reserved -= quantityValue;
    }

    public Sku sku() {
        return sku;
    }

    public int onHand() {
        return onHand;
    }

    public int reserved() {
        return reserved;
    }

    public int available() {
        return onHand - reserved;
    }
}
