package org.smm.archetype.app.order;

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
import org.smm.archetype.domain.DomainException;
import org.smm.archetype.domain.order.Order;
import org.smm.archetype.domain.order.OrderId;
import org.smm.archetype.domain.order.OrderRepository;
import org.smm.archetype.domain.order.event.OrderCancelled;
import org.smm.archetype.domain.order.event.OrderPaid;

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
        assertThat(events).isEmpty();
    }

    @Test
    void paysOrderAndPublishesOrderPaid() {
        OrderView created = service.create(new CreateOrderCommand("customer-1", new BigDecimal("100.00"), "CNY"));

        OrderView paid = service.pay(created.id());

        assertThat(paid.status()).isEqualTo("PAID");
        assertThat(events).hasSize(1);
        assertThat(events.get(0)).isInstanceOf(OrderPaid.class);
        assertThatThrownBy(() -> service.pay(created.id())).isInstanceOf(DomainException.class);
        assertThat(events).hasSize(1);
    }

    @Test
    void cancelsOrderAndPublishesOrderCancelled() {
        OrderView created = service.create(new CreateOrderCommand("customer-1", new BigDecimal("100.00"), "CNY"));

        OrderView cancelled = service.cancel(created.id());

        assertThat(cancelled.status()).isEqualTo("CANCELLED");
        assertThat(events).hasSize(1);
        assertThat(events.get(0)).isInstanceOf(OrderCancelled.class);
        assertThatThrownBy(() -> service.pay(created.id())).isInstanceOf(DomainException.class);
        assertThat(events).hasSize(1);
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

        @Override
        public Optional<Order> findById(OrderId id) {
            return Optional.ofNullable(orders.get(id));
        }

        @Override
        public void save(Order order) {
            orders.put(order.id(), order);
        }
    }
}
