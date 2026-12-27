package ${package}.domain.order.event;

import java.util.Objects;

/** Published contract: only the ID crosses the context boundary, never a domain object. */
public record OrderPaid(String orderId) {

    public OrderPaid {
        Objects.requireNonNull(orderId, "orderId");
    }
}
