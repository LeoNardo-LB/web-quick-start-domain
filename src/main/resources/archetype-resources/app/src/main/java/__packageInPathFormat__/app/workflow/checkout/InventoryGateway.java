package ${package}.app.workflow.checkout;

/**
 * Caller-owned port (Gateway + ACL): checkout asks for this small capability in its own
 * language; infrastructure implements it by calling the inventory application service.
 */
public interface InventoryGateway {

    /** 查询可用量；库存不足不抛异常，由 enough 表示，非法 quantity 由适配器抛 IllegalArgumentException。 */
    StockAvailability checkAvailability(String sku, int quantity);

    /** 为订单预占库存；库存不足或重复预占抛 DomainException。 */
    ReservationSnapshot reserve(String orderId, String sku, int quantity);

    /** 查预占快照；没有对应预占时抛 DomainException。 */
    ReservationSnapshot findReservation(String orderId);
}
