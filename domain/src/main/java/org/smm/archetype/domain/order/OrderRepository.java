package org.smm.archetype.domain.order;

import java.util.Optional;

/** Port: implementation lives in infrastructure. */
public interface OrderRepository {

    Optional<Order> findById(OrderId id);

    void save(Order order);
}
