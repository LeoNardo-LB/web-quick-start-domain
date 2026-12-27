package ${package}.app.workflow.checkout;

import ${package}.app.order.OrderView;

public record CheckoutView(OrderView order, ReservationSnapshot reservation) {
}
