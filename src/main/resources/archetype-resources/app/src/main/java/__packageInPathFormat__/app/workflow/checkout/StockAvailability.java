package ${package}.app.workflow.checkout;

/** Checkout-owned view; the gateway translates inventory's model into this. */
public record StockAvailability(String sku, int requested, int available, boolean enough) {
}
