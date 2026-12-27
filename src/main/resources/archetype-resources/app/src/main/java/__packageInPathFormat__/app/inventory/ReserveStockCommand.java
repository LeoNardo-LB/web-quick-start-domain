package ${package}.app.inventory;

public record ReserveStockCommand(String orderId, String sku, int quantity) {
}
