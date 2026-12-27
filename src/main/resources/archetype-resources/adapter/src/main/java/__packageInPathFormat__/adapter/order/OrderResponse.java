package ${package}.adapter.order;

import java.math.BigDecimal;
import ${package}.app.order.OrderView;

public record OrderResponse(String id, String customerId, BigDecimal amount, String currency, String status) {

    public static OrderResponse from(OrderView view) {
        return new OrderResponse(view.id(), view.customerId(), view.amount(), view.currency(), view.status());
    }
}
