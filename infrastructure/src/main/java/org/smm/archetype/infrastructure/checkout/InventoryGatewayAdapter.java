package org.smm.archetype.infrastructure.checkout;

import org.smm.archetype.app.checkout.InventoryGateway;
import org.smm.archetype.app.checkout.ReservationSnapshot;
import org.smm.archetype.app.checkout.StockAvailability;
import org.smm.archetype.app.inventory.InventoryAppService;
import org.smm.archetype.app.inventory.ReservationView;
import org.smm.archetype.app.inventory.ReserveStockCommand;
import org.smm.archetype.app.inventory.StockView;
import org.smm.archetype.domain.inventory.Quantity;
import org.springframework.stereotype.Component;

/**
 * Anti-corruption layer behind checkout's own Gateway port. Inventory's types never
 * reach checkout: this adapter translates StockView/ReservationView into checkout's
 * StockAvailability/ReservationSnapshot.
 */
@Component
public class InventoryGatewayAdapter implements InventoryGateway {

    private final InventoryAppService inventoryAppService;

    public InventoryGatewayAdapter(InventoryAppService inventoryAppService) {
        this.inventoryAppService = inventoryAppService;
    }

    @Override
    public StockAvailability checkAvailability(String sku, int quantity) {
        Quantity validatedQuantity = new Quantity(quantity);
        StockView stock = inventoryAppService.getStock(sku);
        return new StockAvailability(
                stock.sku(),
                validatedQuantity.value(),
                stock.available(),
                stock.available() >= validatedQuantity.value());
    }

    @Override
    public ReservationSnapshot reserve(String orderId, String sku, int quantity) {
        return toSnapshot(inventoryAppService.reserve(new ReserveStockCommand(orderId, sku, quantity)));
    }

    @Override
    public ReservationSnapshot findReservation(String orderId) {
        return toSnapshot(inventoryAppService.getReservation(orderId));
    }

    private static ReservationSnapshot toSnapshot(ReservationView view) {
        return new ReservationSnapshot(view.orderId(), view.sku(), view.quantity(), view.status());
    }
}
