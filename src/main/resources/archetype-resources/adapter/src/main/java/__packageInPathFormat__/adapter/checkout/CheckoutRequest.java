package ${package}.adapter.checkout;

import java.math.BigDecimal;
import ${package}.app.workflow.checkout.CheckoutCommand;

public record CheckoutRequest(String customerId, String sku, int quantity, BigDecimal amount, String currency) {

    public CheckoutCommand toCommand() {
        return new CheckoutCommand(customerId, sku, quantity, amount, currency);
    }
}
