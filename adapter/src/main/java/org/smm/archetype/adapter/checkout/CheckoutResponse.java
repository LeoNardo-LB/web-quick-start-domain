package org.smm.archetype.adapter.checkout;

import org.smm.archetype.adapter.order.OrderResponse;
import org.smm.archetype.app.checkout.CheckoutView;

public record CheckoutResponse(OrderResponse order, ReservationResponse reservation) {

    public static CheckoutResponse from(CheckoutView view) {
        return new CheckoutResponse(
                OrderResponse.from(view.order()),
                ReservationResponse.from(view.reservation()));
    }
}
