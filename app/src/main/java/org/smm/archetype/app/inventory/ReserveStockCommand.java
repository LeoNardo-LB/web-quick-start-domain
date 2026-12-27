package org.smm.archetype.app.inventory;

public record ReserveStockCommand(String orderId, String sku, int quantity) {
}
