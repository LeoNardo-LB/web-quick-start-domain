package ${package}.app.workflow.checkout;

import ${package}.app.order.OrderAppService;
import ${package}.app.order.OrderView;
import org.springframework.stereotype.Component;

/**
 * Non-transactional orchestrator. Each AppService call below owns its own short
 * transaction; a long-running external/SDK call belongs here, between those steps,
 * never inside @Transactional. This class is deliberately not an *AppService.
 */
@Component
public class CheckoutInspectionWorkflow {

    private final OrderAppService orderAppService;
    private final InventoryGateway inventoryGateway;

    public CheckoutInspectionWorkflow(OrderAppService orderAppService, InventoryGateway inventoryGateway) {
        this.orderAppService = orderAppService;
        this.inventoryGateway = inventoryGateway;
    }

    /** 先读订单再读预占快照；两步各自完成，不共享事务。 */
    public CheckoutView get(String orderId) {
        OrderView order = orderAppService.get(orderId);
        ReservationSnapshot reservation = inventoryGateway.findReservation(orderId);
        return new CheckoutView(order, reservation);
    }
}
