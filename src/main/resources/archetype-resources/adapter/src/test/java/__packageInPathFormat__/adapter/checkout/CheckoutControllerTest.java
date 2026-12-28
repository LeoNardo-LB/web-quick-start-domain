package ${package}.adapter.checkout;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import ${package}.adapter.common.ApiExceptionHandler;
import ${package}.app.workflow.checkout.CheckoutAppService;
import ${package}.app.workflow.checkout.CheckoutInspectionWorkflow;
import ${package}.app.workflow.checkout.InventoryGateway;
import ${package}.app.workflow.checkout.ReservationSnapshot;
import ${package}.app.workflow.checkout.StockAvailability;
import ${package}.app.order.OrderAppService;
import ${package}.kernel.DomainException;
import ${package}.domain.order.Order;
import ${package}.domain.order.OrderId;
import ${package}.domain.order.OrderRepository;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

class CheckoutControllerTest {

    private static final String VALID_BODY =
            "{\"customerId\":\"customer-1\",\"sku\":\"SKU-1\",\"quantity\":2,\"amount\":100.00,\"currency\":\"CNY\"}";

    private MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        OrderAppService orderAppService = new OrderAppService(new InMemoryOrderRepository(), event -> { });
        FakeInventoryGateway gateway = new FakeInventoryGateway();
        CheckoutAppService checkoutAppService = new CheckoutAppService(orderAppService, gateway);
        CheckoutInspectionWorkflow checkoutInspectionWorkflow =
                new CheckoutInspectionWorkflow(orderAppService, gateway);
        mockMvc = MockMvcBuilders.standaloneSetup(
                        new CheckoutController(checkoutAppService, checkoutInspectionWorkflow))
                .setControllerAdvice(new ApiExceptionHandler())
                .build();
    }

    @Test
    void createsCheckoutAndReturnsOrderWithReservation() throws Exception {
        mockMvc.perform(post("/api/checkouts")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(VALID_BODY))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.order.status").value("CREATED"))
                .andExpect(jsonPath("$.reservation.status").value("RESERVED"))
                .andExpect(jsonPath("$.reservation.sku").value("SKU-1"));
    }

    @Test
    void availabilityReturnsGatewayTranslation() throws Exception {
        mockMvc.perform(get("/api/checkouts/availability").param("sku", "SKU-1").param("quantity", "2"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.sku").value("SKU-1"))
                .andExpect(jsonPath("$.enough").value(true));
    }

    @Test
    void paysOrderAndRejectsSecondPayment() throws Exception {
        MvcResult created = mockMvc.perform(post("/api/checkouts")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(VALID_BODY))
                .andExpect(status().isCreated())
                .andReturn();
        String id = JsonPath.read(created.getResponse().getContentAsString(), "$.order.id");

        mockMvc.perform(post("/api/checkouts/{id}/pay", id))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.order.status").value("PAID"));

        mockMvc.perform(post("/api/checkouts/{id}/pay", id))
                .andExpect(status().isConflict());
    }

    @Test
    void returns409ForInsufficientStock() throws Exception {
        String body = VALID_BODY.replace("\"quantity\":2", "\"quantity\":99");
        mockMvc.perform(post("/api/checkouts")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isConflict());
    }

    @Test
    void returns404ForMissingCheckout() throws Exception {
        mockMvc.perform(get("/api/checkouts/{id}", "00000000-0000-0000-0000-000000000000"))
                .andExpect(status().isNotFound());
    }

    @Test
    void returns400ForMalformedOrderId() throws Exception {
        mockMvc.perform(get("/api/checkouts/not-a-uuid")).andExpect(status().isBadRequest());
    }

    private static final class FakeInventoryGateway implements InventoryGateway {

        private final Map<String, ReservationSnapshot> reservations = new HashMap<>();
        private int available = 10;

        @Override
        public StockAvailability checkAvailability(String sku, int quantity) {
            return new StockAvailability(sku, quantity, available, available >= quantity);
        }

        @Override
        public ReservationSnapshot reserve(String orderId, String sku, int quantity) {
            if (quantity > available) {
                throw new DomainException("insufficient stock");
            }
            available -= quantity;
            ReservationSnapshot snapshot = new ReservationSnapshot(orderId, sku, quantity, "RESERVED");
            reservations.put(orderId, snapshot);
            return snapshot;
        }

        @Override
        public ReservationSnapshot findReservation(String orderId) {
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