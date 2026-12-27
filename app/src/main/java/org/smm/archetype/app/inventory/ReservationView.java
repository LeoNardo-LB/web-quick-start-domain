package org.smm.archetype.app.inventory;

import org.smm.archetype.domain.inventory.StockReservation;

public record ReservationView(String orderId, String sku, int quantity, String status) {

    public static ReservationView from(StockReservation reservation) {
        return new ReservationView(
                reservation.orderRef().value(),
                reservation.sku().value(),
                reservation.quantity().value(),
                reservation.status().name());
    }
}
