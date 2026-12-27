package org.smm.archetype.adapter.order;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.math.BigDecimal;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.smm.archetype.adapter.common.ApiExceptionHandler;
import org.smm.archetype.app.order.CreateOrderCommand;
import org.smm.archetype.app.order.OrderAppService;
import org.smm.archetype.app.order.OrderView;
import org.smm.archetype.domain.order.Order;
import org.smm.archetype.domain.order.OrderId;
import org.smm.archetype.domain.order.OrderRepository;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

class OrderControllerTest {

    private OrderAppService orderAppService;
    private MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        orderAppService = new OrderAppService(new InMemoryOrderRepository(), event -> { });
        mockMvc = MockMvcBuilders.standaloneSetup(new OrderController(orderAppService))
                .setControllerAdvice(new ApiExceptionHandler())
                .build();
    }

    @Test
    void getsOrderById() throws Exception {
        OrderView created = orderAppService.create(
                new CreateOrderCommand("customer-1", new BigDecimal("100.00"), "CNY"));

        mockMvc.perform(get("/api/orders/{id}", created.id()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(created.id()))
                .andExpect(jsonPath("$.status").value("CREATED"));
    }

    @Test
    void returns404ForMissingOrder() throws Exception {
        mockMvc.perform(get("/api/orders/{id}", "00000000-0000-0000-0000-000000000000"))
                .andExpect(status().isNotFound());
    }

    @Test
    void returns400ForMalformedOrderId() throws Exception {
        mockMvc.perform(get("/api/orders/not-a-uuid")).andExpect(status().isBadRequest());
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
