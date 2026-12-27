package org.smm.archetype.app.checkout;

/** Checkout-owned snapshot of an inventory reservation; never an inventory domain type. */
public record ReservationSnapshot(String orderId, String sku, int quantity, String status) {
}
