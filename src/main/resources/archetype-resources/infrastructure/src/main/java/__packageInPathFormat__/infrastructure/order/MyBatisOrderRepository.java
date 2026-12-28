package ${package}.infrastructure.order;

import java.util.Optional;
import ${package}.domain.order.CustomerId;
import ${package}.domain.order.Money;
import ${package}.domain.order.Order;
import ${package}.domain.order.OrderId;
import ${package}.domain.order.OrderRepository;
import ${package}.domain.order.OrderStatus;
import org.springframework.stereotype.Repository;

/** MyBatis adapter for the order port. The domain never sees mapper or row types. */
@Repository
public class MyBatisOrderRepository implements OrderRepository {

    private final OrderMapper mapper;

    public MyBatisOrderRepository(OrderMapper mapper) {
        this.mapper = mapper;
    }

    @Override
    public Optional<Order> findById(OrderId id) {
        return Optional.ofNullable(mapper.selectById(id.toString())).map(MyBatisOrderRepository::toDomain);
    }

    @Override
    public void save(Order order) {
        OrderRow row = toRow(order);
        if (mapper.update(row) == 0) {
            // shortcut: update-then-insert is not concurrency-safe; add optimistic locking when writers compete.
            mapper.insert(row);
        }
    }

    private static OrderRow toRow(Order order) {
        OrderRow row = new OrderRow();
        row.setId(order.id().toString());
        row.setCustomerId(order.customerId().value());
        row.setAmount(order.total().amount());
        row.setCurrency(order.total().currency());
        row.setStatus(order.status().name());
        return row;
    }

    private static Order toDomain(OrderRow row) {
        return Order.restore(
                OrderId.parse(row.getId()),
                new CustomerId(row.getCustomerId()),
                new Money(row.getAmount(), row.getCurrency()),
                OrderStatus.valueOf(row.getStatus()));
    }
}
