package org.smm.archetype.adapter.order;

import java.math.BigDecimal;
import org.smm.archetype.app.order.OrderView;

public record OrderResponse(String id, String customerId, BigDecimal amount, String currency, String status) {

    public static OrderResponse from(OrderView view) {
        return new OrderResponse(view.id(), view.customerId(), view.amount(), view.currency(), view.status());
    }
}
