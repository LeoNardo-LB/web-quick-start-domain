package ${package}.domain.order.event;

import java.util.Objects;

/** Published contract: only the ID crosses the context boundary, never a domain object. */
public record OrderCancelled(String orderId) {

    public OrderCancelled {
        Objects.requireNonNull(orderId, "orderId");
    }
}
