package ${package}.app.inventory;

import ${package}.domain.inventory.StockReservation;

/** 预占的读模型；字段是字符串/基本类型，不暴露库存领域对象。 */
public record ReservationView(String orderId, String sku, int quantity, String status) {

    public static ReservationView from(StockReservation reservation) {
        return new ReservationView(
                reservation.orderRef().value(),
                reservation.sku().value(),
                reservation.quantity().value(),
                reservation.status().name());
    }
}
