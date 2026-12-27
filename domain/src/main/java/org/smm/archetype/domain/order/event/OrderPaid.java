package org.smm.archetype.domain.order.event;

import java.util.Objects;
import org.smm.archetype.domain.order.OrderId;

/** Published by the order context after an order has been paid. */
public record OrderPaid(OrderId orderId) {

    public OrderPaid {
        Objects.requireNonNull(orderId, "orderId");
    }
}
