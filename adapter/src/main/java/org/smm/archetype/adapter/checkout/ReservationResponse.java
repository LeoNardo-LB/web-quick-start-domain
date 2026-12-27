package org.smm.archetype.adapter.checkout;

import org.smm.archetype.app.checkout.ReservationSnapshot;

public record ReservationResponse(String orderId, String sku, int quantity, String status) {

    public static ReservationResponse from(ReservationSnapshot snapshot) {
        return new ReservationResponse(snapshot.orderId(), snapshot.sku(), snapshot.quantity(), snapshot.status());
    }
}
