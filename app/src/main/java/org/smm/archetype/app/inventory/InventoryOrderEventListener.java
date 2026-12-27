package org.smm.archetype.app.inventory;

import org.smm.archetype.domain.order.event.OrderCancelled;
import org.smm.archetype.domain.order.event.OrderPaid;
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

    @EventListener
    public void on(OrderPaid event) {
        inventoryAppService.confirm(event.orderId().toString());
    }

    @EventListener
    public void on(OrderCancelled event) {
        inventoryAppService.release(event.orderId().toString());
    }
}
