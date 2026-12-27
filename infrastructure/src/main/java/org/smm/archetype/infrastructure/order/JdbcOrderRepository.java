package org.smm.archetype.infrastructure.order;

import java.util.Optional;
import org.smm.archetype.domain.order.CustomerId;
import org.smm.archetype.domain.order.Money;
import org.smm.archetype.domain.order.Order;
import org.smm.archetype.domain.order.OrderId;
import org.smm.archetype.domain.order.OrderRepository;
import org.smm.archetype.domain.order.OrderStatus;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

/** JDBC implementation of the domain port. No domain logic lives here. */
@Repository
public class JdbcOrderRepository implements OrderRepository {

    private final JdbcClient jdbc;

    public JdbcOrderRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public Optional<Order> findById(OrderId id) {
        return jdbc.sql("""
                        SELECT id, customer_id, amount, currency, status
                        FROM orders
                        WHERE id = :id
                        """)
                .param("id", id.toString())
                .query((rs, rowNum) -> Order.restore(
                        OrderId.parse(rs.getString("id")),
                        new CustomerId(rs.getString("customer_id")),
                        new Money(rs.getBigDecimal("amount"), rs.getString("currency")),
                        OrderStatus.valueOf(rs.getString("status"))))
                .optional();
    }

    @Override
    public void save(Order order) {
        int updated = jdbc.sql("""
                        UPDATE orders
                        SET customer_id = :customerId, amount = :amount, currency = :currency, status = :status
                        WHERE id = :id
                        """)
                .param("customerId", order.customerId().value())
                .param("amount", order.total().amount())
                .param("currency", order.total().currency())
                .param("status", order.status().name())
                .param("id", order.id().toString())
                .update();

        if (updated == 0) {
            // shortcut: update-then-insert is not concurrency-safe; add optimistic locking when writers compete.
            jdbc.sql("""
                            INSERT INTO orders (id, customer_id, amount, currency, status)
                            VALUES (:id, :customerId, :amount, :currency, :status)
                            """)
                    .param("id", order.id().toString())
                    .param("customerId", order.customerId().value())
                    .param("amount", order.total().amount())
                    .param("currency", order.total().currency())
                    .param("status", order.status().name())
                    .update();
        }
    }
}
