package org.smm.archetype.app.checkout;

/** Checkout-owned view; the gateway translates inventory's model into this. */
public record StockAvailability(String sku, int requested, int available, boolean enough) {
}
