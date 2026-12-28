package ${package}.app.order;

import ${package}.domain.order.CustomerId;
import ${package}.domain.order.Money;
import ${package}.domain.order.Order;
import ${package}.domain.order.OrderId;
import ${package}.domain.order.OrderRepository;
import ${package}.domain.order.event.OrderCancelled;
import ${package}.domain.order.event.OrderPaid;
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

    /** 创建并保存订单；不发布事件。 */
    @Transactional
    public OrderView create(CreateOrderCommand command) {
        Order order = Order.place(
                new CustomerId(command.customerId()),
                new Money(command.amount(), command.currency()));
        orderRepository.save(order);
        return OrderView.from(order);
    }

    /** 支付订单并发布 OrderPaid；订单不存在或状态非法时失败。 */
    @Transactional
    public OrderView pay(String orderId) {
        Order order = load(orderId);
        order.pay();
        orderRepository.save(order);
        events.publishEvent(new OrderPaid(order.id().toString()));
        return OrderView.from(order);
    }

    /** 取消订单并发布 OrderCancelled；订单不存在或状态非法时失败。 */
    @Transactional
    public OrderView cancel(String orderId) {
        Order order = load(orderId);
        order.cancel();
        orderRepository.save(order);
        events.publishEvent(new OrderCancelled(order.id().toString()));
        return OrderView.from(order);
    }

    /** 只读查询订单；不存在时抛 OrderNotFoundException。 */
    @Transactional(readOnly = true)
    public OrderView get(String orderId) {
        return OrderView.from(load(orderId));
    }

    private Order load(String orderId) {
        return orderRepository.findById(OrderId.parse(orderId))
                .orElseThrow(() -> new OrderNotFoundException(orderId));
    }
}
