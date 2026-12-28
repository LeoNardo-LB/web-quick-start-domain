package ${package}.app.inventory;

import ${package}.domain.inventory.Stock;

/** 库存读模型；available 是 onHand - reserved。 */
public record StockView(String sku, int onHand, int reserved, int available) {

    public static StockView from(Stock stock) {
        return new StockView(
                stock.sku().value(),
                stock.onHand(),
                stock.reserved(),
                stock.available());
    }
}
