package org.smm.archetype.app.order;

import java.math.BigDecimal;

public record CreateOrderCommand(String customerId, BigDecimal amount, String currency) {
}
