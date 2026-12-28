package ${package}.app.workflow.checkout;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import ${package}.app.order.OrderAppService;
import ${package}.domain.order.Order;
import ${package}.domain.order.OrderId;
import ${package}.domain.order.OrderRepository;
import ${package}.domain.order.event.OrderPaid;

class CheckoutAppServiceTest {

    private List<Object> events;
    private FakeInventoryGateway gateway;
    private CheckoutAppService service;
    private CheckoutInspectionWorkflow workflow;

    @BeforeEach
    void setUp() {
        events = new ArrayList<>();
        OrderAppService orderAppService = new OrderAppService(new InMemoryOrderRepository(), events::add);
        gateway = new FakeInventoryGateway();
        service = new CheckoutAppService(orderAppService, gateway);
        workflow = new CheckoutInspectionWorkflow(orderAppService, gateway);
    }

    @Test
    void checkoutCreatesOrderThenReservesStock() {
        CheckoutView view = service.checkout(new CheckoutCommand("customer-1", "SKU-1", 2,
                new BigDecimal("100.00"), "CNY"));

        assertThat(view.order().status()).isEqualTo("CREATED");
        assertThat(view.reservation().status()).isEqualTo("RESERVED");
        assertThat(gateway.calls).containsExactly("reserve:" + view.order().id());
    }

    @Test
    void payPaysOrderAndReadsReservationSnapshot() {
        CheckoutView created = service.checkout(new CheckoutCommand("customer-1", "SKU-1", 2,
                new BigDecimal("100.00"), "CNY"));
        events.clear();

        CheckoutView paid = service.pay(created.order().id());

        assertThat(paid.order().status()).isEqualTo("PAID");
        assertThat(events).hasSize(1);
        assertThat(events.get(0)).isInstanceOf(OrderPaid.class);
        assertThat(gateway.calls).contains("find:" + created.order().id());
    }

    @Test
    void cancelCancelsOrderAndReadsReservationSnapshot() {
        CheckoutView created = service.checkout(new CheckoutCommand("customer-1", "SKU-1", 2,
                new BigDecimal("100.00"), "CNY"));
        events.clear();

        CheckoutView cancelled = service.cancel(created.order().id());

        assertThat(cancelled.order().status()).isEqualTo("CANCELLED");
        assertThat(events).hasSize(1);
        assertThat(gateway.calls).contains("find:" + created.order().id());
    }

    @Test
    void inspectionWorkflowReadsOrderAndReservationWithoutPublishing() {
        CheckoutView created = service.checkout(new CheckoutCommand("customer-1", "SKU-1", 2,
                new BigDecimal("100.00"), "CNY"));
        events.clear();

        CheckoutView loaded = workflow.get(created.order().id());

        assertThat(loaded.order().id()).isEqualTo(created.order().id());
        assertThat(loaded.reservation().status()).isEqualTo("RESERVED");
        assertThat(events).isEmpty();
        assertThat(gateway.calls).contains("find:" + created.order().id());
    }

    @Test
    void availabilityDelegatesToGateway() {
        StockAvailability availability = service.availability("SKU-1", 2);

        assertThat(availability.enough()).isTrue();
        assertThat(availability.sku()).isEqualTo("SKU-1");
        assertThat(gateway.calls).containsExactly("check:SKU-1:2");
    }

    private static final class FakeInventoryGateway implements InventoryGateway {

        private final List<String> calls = new ArrayList<>();
        private final Map<String, ReservationSnapshot> reservations = new HashMap<>();

        @Override
        public StockAvailability checkAvailability(String sku, int quantity) {
            calls.add("check:" + sku + ":" + quantity);
            return new StockAvailability(sku, quantity, 10, true);
        }

        @Override
        public ReservationSnapshot reserve(String orderId, String sku, int quantity) {
            calls.add("reserve:" + orderId);
            ReservationSnapshot snapshot = new ReservationSnapshot(orderId, sku, quantity, "RESERVED");
            reservations.put(orderId, snapshot);
            return snapshot;
        }

        @Override
        public ReservationSnapshot findReservation(String orderId) {
            calls.add("find:" + orderId);
            return reservations.get(orderId);
        }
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