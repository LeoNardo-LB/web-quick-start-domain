package ${package}.app.inventory;

import ${package}.domain.inventory.Stock;

public record StockView(String sku, int onHand, int reserved, int available) {

    public static StockView from(Stock stock) {
        return new StockView(
                stock.sku().value(),
                stock.onHand(),
                stock.reserved(),
                stock.available());
    }
}
