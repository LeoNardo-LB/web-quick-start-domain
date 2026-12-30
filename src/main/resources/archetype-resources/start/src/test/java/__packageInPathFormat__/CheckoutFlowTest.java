package ${package};

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
import java.math.BigDecimal;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;
import ${package}.app.order.CreateOrderCommand;
import ${package}.app.order.OrderAppService;
import ${package}.app.order.OrderView;

/**
 * Full-stack (HTTP -> Spring -> domain -> MyBatis/SQLite) coverage for the three
 * interaction templates: gateway availability, orchestration, and domain events.
 */
@SpringBootTest
@ActiveProfiles("test")
class CheckoutFlowTest {

    private static final String CHECKOUT_BODY =
            "{\"customerId\":\"customer-1\",\"sku\":\"SKU-1\",\"quantity\":3,\"amount\":300.00,\"currency\":\"CNY\"}";

    @Autowired
    private WebApplicationContext context;

    @Autowired
    private JdbcTemplate jdbc;

    @Autowired
    private OrderAppService orderAppService;

    private MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        jdbc.update("DELETE FROM stock_reservation");
        jdbc.update("DELETE FROM orders");
        jdbc.update("DELETE FROM stock");
        jdbc.update("INSERT INTO stock (sku, on_hand, reserved) VALUES ('SKU-1', 10, 0)");
        mockMvc = MockMvcBuilders.webAppContextSetup(context).build();
    }

    @Test
    void gatewayAvailabilityTranslatesStockIntoCheckoutView() throws Exception {
        mockMvc.perform(get("/api/checkouts/availability").param("sku", "SKU-1").param("quantity", "3"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.available").value(10))
                .andExpect(jsonPath("$.requested").value(3))
                .andExpect(jsonPath("$.enough").value(true));

        mockMvc.perform(get("/api/checkouts/availability").param("sku", "SKU-1").param("quantity", "11"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.enough").value(false));
    }

    @Test
    void orchestrationCreatesOrderAndReservesStock() throws Exception {
        String orderId = createCheckout();

        assertThat(count("orders")).isEqualTo(1);
        assertThat(count("stock_reservation")).isEqualTo(1);
        assertThat(intColumn("reserved")).isEqualTo(3);

        mockMvc.perform(get("/api/checkouts/{id}", orderId))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.order.status").value("CREATED"))
                .andExpect(jsonPath("$.reservation.status").value("RESERVED"));
    }

    @Test
    void insufficientStockRollsBackTheWholeOrchestration() throws Exception {
        mockMvc.perform(post("/api/checkouts")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(CHECKOUT_BODY.replace("\"quantity\":3", "\"quantity\":11")))
                .andExpect(status().isConflict());

        assertThat(count("orders")).isZero();
        assertThat(count("stock_reservation")).isZero();
        assertThat(intColumn("reserved")).isZero();
    }

    @Test
    void payPublishesOrderPaidAndListenerConfirmsReservation() throws Exception {
        String orderId = createCheckout();

        mockMvc.perform(post("/api/checkouts/{id}/pay", orderId))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.order.status").value("PAID"))
                .andExpect(jsonPath("$.reservation.status").value("CONFIRMED"));

        assertThat(intColumn("on_hand")).isEqualTo(7);
        assertThat(intColumn("reserved")).isZero();

        mockMvc.perform(post("/api/checkouts/{id}/pay", orderId))
                .andExpect(status().isConflict());
        assertThat(intColumn("on_hand")).isEqualTo(7);
    }

    @Test
    void cancelPublishesOrderCancelledAndListenerReleasesReservation() throws Exception {
        String orderId = createCheckout();

        mockMvc.perform(post("/api/checkouts/{id}/cancel", orderId))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.order.status").value("CANCELLED"))
                .andExpect(jsonPath("$.reservation.status").value("RELEASED"));

        assertThat(intColumn("on_hand")).isEqualTo(10);
        assertThat(intColumn("reserved")).isZero();

        mockMvc.perform(post("/api/checkouts/{id}/pay", orderId))
                .andExpect(status().isConflict());
        assertThat(intColumn("on_hand")).isEqualTo(10);
    }

    @Test
    void listenerFailureRollsBackOrderPayment() throws Exception {
        // An order created outside checkout has no inventory reservation.
        OrderView order = orderAppService.create(
                new CreateOrderCommand("customer-1", new BigDecimal("300.00"), "CNY"));

        mockMvc.perform(post("/api/checkouts/{id}/pay", order.id()))
                .andExpect(status().isConflict());

        assertThat(jdbc.queryForObject("SELECT status FROM orders WHERE id = ?", String.class, order.id()))
                .isEqualTo("CREATED");
    }

    private String createCheckout() throws Exception {
        MvcResult result = mockMvc.perform(post("/api/checkouts")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(CHECKOUT_BODY))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.order.status").value("CREATED"))
                .andExpect(jsonPath("$.reservation.status").value("RESERVED"))
                .andReturn();
        return JsonPath.read(result.getResponse().getContentAsString(), "$.order.id");
    }

    private int count(String table) {
        Integer value = jdbc.queryForObject("SELECT COUNT(*) FROM " + table, Integer.class);
        return value == null ? 0 : value;
    }

    private int intColumn(String column) {
        Integer value = jdbc.queryForObject("SELECT " + column + " FROM stock WHERE sku = 'SKU-1'", Integer.class);
        return value == null ? 0 : value;
    }
}