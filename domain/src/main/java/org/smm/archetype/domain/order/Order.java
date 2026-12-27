package org.smm.archetype.domain.order;

import java.util.Objects;
import org.smm.archetype.domain.DomainException;

/**
 * Aggregate root. State can only be changed through its behaviour methods, and every
 * transition is guarded here rather than in a service.
 */
public final class Order {

    private final OrderId id;
    private final CustomerId customerId;
    private final Money total;
    private OrderStatus status;

    private Order(OrderId id, CustomerId customerId, Money total, OrderStatus status) {
        this.id = Objects.requireNonNull(id, "id");
        this.customerId = Objects.requireNonNull(customerId, "customerId");
        this.total = Objects.requireNonNull(total, "total");
        this.status = Objects.requireNonNull(status, "status");
    }

    public static Order place(CustomerId customerId, Money total) {
        Objects.requireNonNull(customerId, "customerId");
        Objects.requireNonNull(total, "total");
        if (!total.isPositive()) {
            throw new DomainException("order total must be positive");
        }
        return new Order(OrderId.newId(), customerId, total, OrderStatus.CREATED);
    }

    /** Rebuilds an order from persistence data. */
    public static Order restore(OrderId id, CustomerId customerId, Money total, OrderStatus status) {
        return new Order(id, customerId, total, status);
    }

    public void pay() {
        if (status != OrderStatus.CREATED) {
            throw new DomainException("order cannot be paid in status " + status);
        }
        status = OrderStatus.PAID;
    }

    public void cancel() {
        if (status != OrderStatus.CREATED) {
            throw new DomainException("order cannot be cancelled in status " + status);
        }
        status = OrderStatus.CANCELLED;
    }

    public OrderId id() {
        return id;
    }

    public CustomerId customerId() {
        return customerId;
    }

    public Money total() {
        return total;
    }

    public OrderStatus status() {
        return status;
    }
}
