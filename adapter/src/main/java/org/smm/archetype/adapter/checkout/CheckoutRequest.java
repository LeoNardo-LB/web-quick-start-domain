package org.smm.archetype.adapter.checkout;

import java.math.BigDecimal;
import org.smm.archetype.app.checkout.CheckoutCommand;

public record CheckoutRequest(String customerId, String sku, int quantity, BigDecimal amount, String currency) {

    public CheckoutCommand toCommand() {
        return new CheckoutCommand(customerId, sku, quantity, amount, currency);
    }
}
