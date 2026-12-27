package org.smm.archetype.adapter.order;

import java.math.BigDecimal;
import org.smm.archetype.app.order.CreateOrderCommand;

public record CreateOrderRequest(String customerId, BigDecimal amount, String currency) {

    public CreateOrderCommand toCommand() {
        return new CreateOrderCommand(customerId, amount, currency);
    }
}
