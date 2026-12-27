package org.smm.archetype.adapter.order;

import java.net.URI;
import org.smm.archetype.app.order.OrderAppService;
import org.smm.archetype.app.order.OrderView;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/orders")
public class OrderController {

    private final OrderAppService orderAppService;

    public OrderController(OrderAppService orderAppService) {
        this.orderAppService = orderAppService;
    }

    @PostMapping
    public ResponseEntity<OrderResponse> create(@RequestBody CreateOrderRequest request) {
        OrderView view = orderAppService.create(request.toCommand());
        return ResponseEntity.created(URI.create("/api/orders/" + view.id())).body(OrderResponse.from(view));
    }

    @GetMapping("/{id}")
    public OrderResponse get(@PathVariable String id) {
        return OrderResponse.from(orderAppService.get(id));
    }

    @PostMapping("/{id}/pay")
    public OrderResponse pay(@PathVariable String id) {
        return OrderResponse.from(orderAppService.pay(id));
    }

    @PostMapping("/{id}/cancel")
    public OrderResponse cancel(@PathVariable String id) {
        return OrderResponse.from(orderAppService.cancel(id));
    }
}
