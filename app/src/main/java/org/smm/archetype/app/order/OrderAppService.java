package org.smm.archetype.app.order;

import org.smm.archetype.domain.order.CustomerId;
import org.smm.archetype.domain.order.Money;
import org.smm.archetype.domain.order.Order;
import org.smm.archetype.domain.order.OrderId;
import org.smm.archetype.domain.order.OrderRepository;
import org.smm.archetype.domain.order.event.OrderCancelled;
import org.smm.archetype.domain.order.event.OrderPaid;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Application layer: one use case per method, transactions only here. */
@Service
public class OrderAppService {

    private final OrderRepository orderRepository;
    private final ApplicationEventPublisher events;

    public OrderAppService(OrderRepository orderRepository, ApplicationEventPublisher events) {
        this.orderRepository = orderRepository;
        this.events = events;
    }

    @Transactional
    public OrderView create(CreateOrderCommand command) {
        Order order = Order.place(
                new CustomerId(command.customerId()),
                new Money(command.amount(), command.currency()));
        orderRepository.save(order);
        return OrderView.from(order);
    }

    @Transactional
    public OrderView pay(String orderId) {
        Order order = load(orderId);
        order.pay();
        orderRepository.save(order);
        events.publishEvent(new OrderPaid(order.id()));
        return OrderView.from(order);
    }

    @Transactional
    public OrderView cancel(String orderId) {
        Order order = load(orderId);
        order.cancel();
        orderRepository.save(order);
        events.publishEvent(new OrderCancelled(order.id()));
        return OrderView.from(order);
    }

    @Transactional(readOnly = true)
    public OrderView get(String orderId) {
        return OrderView.from(load(orderId));
    }

    private Order load(String orderId) {
        return orderRepository.findById(OrderId.parse(orderId))
                .orElseThrow(() -> new OrderNotFoundException(orderId));
    }
}
