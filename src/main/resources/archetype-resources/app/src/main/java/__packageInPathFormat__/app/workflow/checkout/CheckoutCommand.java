package ${package}.app.workflow.checkout;

import java.math.BigDecimal;

/** 下单编排的输入；同时包含订单金额与库存预占参数。 */
public record CheckoutCommand(
        String customerId, String sku, int quantity, BigDecimal amount, String currency) {
}
