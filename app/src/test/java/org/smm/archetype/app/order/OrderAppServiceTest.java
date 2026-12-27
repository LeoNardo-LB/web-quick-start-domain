package org.smm.archetype.app.order;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.math.BigDecimal;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.smm.archetype.domain.DomainException;
import org.smm.archetype.domain.order.Order;
import org.smm.archetype.domain.order.OrderId;
import org.smm.archetype.domain.order.OrderRepository;

class OrderAppServiceTest {

    private InMemoryOrderRepository repository;
    private OrderAppService service;

    @BeforeEach
    void setUp() {
        repository = new InMemoryOrderRepository();
        service = new OrderAppService(repository);
    }

    @Test
    void createsOrderAndPersistsIt() {
        OrderView view = service.create(new CreateOrderCommand("customer-1", new BigDecimal("100.00"), "CNY"));

        assertThat(view.status()).isEqualTo("CREATED");
        assertThat(repository.findById(OrderId.parse(view.id()))).isPresent();
    }

    @Test
    void paysOrder() {
        OrderView created = service.create(new CreateOrderCommand("customer-1", new BigDecimal("100.00"), "CNY"));

        OrderView paid = service.pay(created.id());

        assertThat(paid.status()).isEqualTo("PAID");
        assertThatThrownBy(() -> service.pay(created.id())).isInstanceOf(DomainException.class);
    }

    @Test
    void cancelsOrderAndRejectsLaterPayment() {
        OrderView created = service.create(new CreateOrderCommand("customer-1", new BigDecimal("100.00"), "CNY"));

        OrderView cancelled = service.cancel(created.id());

        assertThat(cancelled.status()).isEqualTo("CANCELLED");
        assertThatThrownBy(() -> service.pay(created.id())).isInstanceOf(DomainException.class);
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
