package ${package}.app.inventory;

import ${package}.domain.order.event.OrderCancelled;
import ${package}.domain.order.event.OrderPaid;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

/**
 * Choreography template: the order context publishes facts; inventory subscribes.
 * @EventListener runs synchronously in the publisher's transaction here, so a failure
 * rolls back the order state as well. Cross-process delivery would need an outbox.
 */
@Component
public class InventoryOrderEventListener {

    private final InventoryAppService inventoryAppService;

    public InventoryOrderEventListener(InventoryAppService inventoryAppService) {
        this.inventoryAppService = inventoryAppService;
    }

    /** 收到 OrderPaid：确认对应预占；异常会沿同步事件传播并回滚发布方事务。 */
    @EventListener
    public void on(OrderPaid event) {
        inventoryAppService.confirm(event.orderId());
    }

    /** 收到 OrderCancelled：释放对应预占；异常会沿同步事件传播并回滚发布方事务。 */
    @EventListener
    public void on(OrderCancelled event) {
        inventoryAppService.release(event.orderId());
    }
}
