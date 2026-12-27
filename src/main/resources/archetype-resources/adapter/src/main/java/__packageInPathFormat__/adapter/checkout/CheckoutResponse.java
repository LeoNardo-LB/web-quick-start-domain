package ${package}.adapter.checkout;

import ${package}.adapter.order.OrderResponse;
import ${package}.app.workflow.checkout.CheckoutView;

public record CheckoutResponse(OrderResponse order, ReservationResponse reservation) {

    public static CheckoutResponse from(CheckoutView view) {
        return new CheckoutResponse(
                OrderResponse.from(view.order()),
                ReservationResponse.from(view.reservation()));
    }
}
