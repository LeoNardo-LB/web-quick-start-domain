package org.smm.archetype.app.checkout;

import java.math.BigDecimal;

public record CheckoutCommand(
        String customerId, String sku, int quantity, BigDecimal amount, String currency) {
}
