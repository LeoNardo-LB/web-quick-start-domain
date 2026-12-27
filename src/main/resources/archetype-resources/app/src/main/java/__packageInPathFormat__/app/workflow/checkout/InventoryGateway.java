package ${package}.app.workflow.checkout;

/**
 * Caller-owned port (Gateway + ACL): checkout asks for this small capability in its own
 * language; infrastructure implements it by calling the inventory application service.
 */
public interface InventoryGateway {

    StockAvailability checkAvailability(String sku, int quantity);

    ReservationSnapshot reserve(String orderId, String sku, int quantity);

    ReservationSnapshot findReservation(String orderId);
}
