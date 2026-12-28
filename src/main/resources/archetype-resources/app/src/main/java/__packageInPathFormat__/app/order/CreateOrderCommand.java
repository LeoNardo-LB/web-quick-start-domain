package ${package}.app.order;

import java.math.BigDecimal;

/** 创建订单的输入；金额与币种的合法值由领域值对象校验。 */
public record CreateOrderCommand(String customerId, BigDecimal amount, String currency) {
}
