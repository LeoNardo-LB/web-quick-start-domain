package org.smm.archetype.domain.order.event;

import java.util.Objects;
import org.smm.archetype.domain.order.OrderId;

/** Published by the order context after an order has been cancelled. */
public record OrderCancelled(OrderId orderId) {

    public OrderCancelled {
        Objects.requireNonNull(orderId, "orderId");
    }
}
