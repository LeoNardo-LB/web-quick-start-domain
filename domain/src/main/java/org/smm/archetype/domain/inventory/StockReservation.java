package org.smm.archetype.domain.inventory;

import java.util.Objects;
import org.smm.archetype.domain.DomainException;

/** One order reserves one SKU in this example. */
public final class StockReservation {

    private final OrderRef orderRef;
    private final Sku sku;
    private final Quantity quantity;
    private ReservationStatus status;

    private StockReservation(OrderRef orderRef, Sku sku, Quantity quantity, ReservationStatus status) {
        this.orderRef = Objects.requireNonNull(orderRef, "orderRef");
        this.sku = Objects.requireNonNull(sku, "sku");
        this.quantity = Objects.requireNonNull(quantity, "quantity");
        this.status = Objects.requireNonNull(status, "status");
    }

    public static StockReservation reserve(OrderRef orderRef, Sku sku, Quantity quantity) {
        return new StockReservation(orderRef, sku, quantity, ReservationStatus.RESERVED);
    }

    public static StockReservation restore(
            OrderRef orderRef, Sku sku, Quantity quantity, ReservationStatus status) {
        return new StockReservation(orderRef, sku, quantity, status);
    }

    public void confirm() {
        if (status != ReservationStatus.RESERVED) {
            throw new DomainException("reservation cannot be confirmed in status " + status);
        }
        status = ReservationStatus.CONFIRMED;
    }

    public void release() {
        if (status != ReservationStatus.RESERVED) {
            throw new DomainException("reservation cannot be released in status " + status);
        }
        status = ReservationStatus.RELEASED;
    }

    public OrderRef orderRef() {
        return orderRef;
    }

    public Sku sku() {
        return sku;
    }

    public Quantity quantity() {
        return quantity;
    }

    public ReservationStatus status() {
        return status;
    }
}
