package ${package}.app.order;

import java.math.BigDecimal;
import ${package}.domain.order.Order;

/** 订单读模型；id 用字符串，状态用枚举名。 */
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
