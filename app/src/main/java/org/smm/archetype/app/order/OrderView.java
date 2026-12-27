package org.smm.archetype.app.order;

import java.math.BigDecimal;
import org.smm.archetype.domain.order.Order;

public record OrderView(String id, String customerId, BigDecimal amount, String currency, String status) {

    public static OrderView from(Order order) {
        return new OrderView(
                order.id().toString(),
                order.customerId().value(),
                order.total().amount(),
                order.total().currency(),
                order.status().name());
    }
}
