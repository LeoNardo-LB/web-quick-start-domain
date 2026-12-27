package org.smm.archetype.app.checkout;

import org.smm.archetype.app.order.CreateOrderCommand;
import org.smm.archetype.app.order.OrderAppService;
import org.smm.archetype.app.order.OrderView;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Application-layer coordinator. It owns the checkout use case and its transaction;
 * it does not own any order or inventory rules.
 */
@Service
public class CheckoutAppService {

    private final OrderAppService orderAppService;
    private final InventoryGateway inventoryGateway;

    public CheckoutAppService(OrderAppService orderAppService, InventoryGateway inventoryGateway) {
        this.orderAppService = orderAppService;
        this.inventoryGateway = inventoryGateway;
    }

    /** Orchestration template: create the order, then reserve stock in one local transaction. */
    @Transactional
    public CheckoutView checkout(CheckoutCommand command) {
        OrderView order = orderAppService.create(new CreateOrderCommand(
                command.customerId(), command.amount(), command.currency()));
        ReservationSnapshot reservation =
                inventoryGateway.reserve(order.id(), command.sku(), command.quantity());
        return new CheckoutView(order, reservation);
    }

    /**
     * No direct inventory call here: OrderAppService publishes OrderPaid and the
     * inventory listener confirms the reservation. We only read its snapshot afterwards.
     */
    @Transactional
    public CheckoutView pay(String orderId) {
        OrderView order = orderAppService.pay(orderId);
        return new CheckoutView(order, inventoryGateway.findReservation(orderId));
    }

    @Transactional
    public CheckoutView cancel(String orderId) {
        OrderView order = orderAppService.cancel(orderId);
        return new CheckoutView(order, inventoryGateway.findReservation(orderId));
    }

    @Transactional(readOnly = true)
    public CheckoutView get(String orderId) {
        return new CheckoutView(orderAppService.get(orderId), inventoryGateway.findReservation(orderId));
    }

    /** Gateway template: the availability query only knows the checkout-owned port. */
    @Transactional(readOnly = true)
    public StockAvailability availability(String sku, int quantity) {
        return inventoryGateway.checkAvailability(sku, quantity);
    }
}
