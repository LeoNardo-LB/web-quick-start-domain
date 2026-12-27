package ${package}.app.order;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import ${package}.kernel.DomainException;
import ${package}.domain.order.Order;
import ${package}.domain.order.OrderId;
import ${package}.domain.order.OrderRepository;
import ${package}.domain.order.event.OrderCancelled;
import ${package}.domain.order.event.OrderPaid;

class OrderAppServiceTest {

    private InMemoryOrderRepository repository;
    private List<Object> events;
    private OrderAppService service;

    @BeforeEach
    void setUp() {
        repository = new InMemoryOrderRepository();
        events = new ArrayList<>();
        service = new OrderAppService(repository, events::add);
    }

    @Test
    void createsOrderAndPersistsItWithoutPublishingAnEvent() {
        OrderView view = service.create(new CreateOrderCommand("customer-1", new BigDecimal("100.00"), "CNY"));

        assertThat(view.status()).isEqualTo("CREATED");
        assertThat(repository.findById(OrderId.parse(view.id()))).isPresent();
        assertThat(repository.saves).isEqualTo(1);
        assertThat(events).isEmpty();
    }

    @Test
    void paysOrderAndPublishesOrderPaid() {
        OrderView created = service.create(new CreateOrderCommand("customer-1", new BigDecimal("100.00"), "CNY"));

        OrderView paid = service.pay(created.id());

        assertThat(paid.status()).isEqualTo("PAID");
        assertThat(repository.saves).isEqualTo(2);
        assertThat(events).hasSize(1);
        assertThat(events.get(0)).isInstanceOf(OrderPaid.class);
        assertThat(((OrderPaid) events.get(0)).orderId()).isEqualTo(created.id());
        assertThatThrownBy(() -> service.pay(created.id())).isInstanceOf(DomainException.class);
        assertThat(repository.saves).isEqualTo(2);
        assertThat(events).hasSize(1);
    }

    @Test
    void cancelsOrderAndPublishesOrderCancelled() {
        OrderView created = service.create(new CreateOrderCommand("customer-1", new BigDecimal("100.00"), "CNY"));

        OrderView cancelled = service.cancel(created.id());

        assertThat(cancelled.status()).isEqualTo("CANCELLED");
        assertThat(repository.saves).isEqualTo(2);
        assertThat(events).hasSize(1);
        assertThat(events.get(0)).isInstanceOf(OrderCancelled.class);
        assertThat(((OrderCancelled) events.get(0)).orderId()).isEqualTo(created.id());
        assertThatThrownBy(() -> service.pay(created.id())).isInstanceOf(DomainException.class);
        assertThat(repository.saves).isEqualTo(2);
        assertThat(events).hasSize(1);
    }

    @Test
    void returnsAnExistingOrderWithoutPublishingAnEvent() {
        OrderView created = service.create(
                new CreateOrderCommand("customer-1", new BigDecimal("100.00"), "CNY"));
        events.clear();

        OrderView loaded = service.get(created.id());

        assertThat(loaded).isEqualTo(created);
        assertThat(events).isEmpty();
    }

    @Test
    void reportsMissingOrder() {
        assertThatThrownBy(() -> service.get(UUID.randomUUID().toString()))
                .isInstanceOf(OrderNotFoundException.class);
    }

    @Test
    void rejectsMalformedOrderId() {
        assertThatThrownBy(() -> service.get("not-a-uuid"))
                .isInstanceOf(IllegalArgumentException.class);
    }

    private static final class InMemoryOrderRepository implements OrderRepository {

        private final Map<OrderId, Order> orders = new HashMap<>();
        private int saves;

        @Override
        public Optional<Order> findById(OrderId id) {
            return Optional.ofNullable(orders.get(id));
        }

        @Override
        public void save(Order order) {
            saves++;
            orders.put(order.id(), order);
        }
    }
}