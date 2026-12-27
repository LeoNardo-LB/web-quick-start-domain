package org.smm.archetype.app.checkout;

import org.smm.archetype.app.order.OrderView;

public record CheckoutView(OrderView order, ReservationSnapshot reservation) {
}
