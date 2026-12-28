package ${package}.app.inventory;

/** 预占库存的输入；由调用方以字符串/基本类型提供。 */
public record ReserveStockCommand(String orderId, String sku, int quantity) {
}
