package ${package}.infrastructure.integration.checkout;

import ${package}.app.workflow.checkout.InventoryGateway;
import ${package}.app.workflow.checkout.ReservationSnapshot;
import ${package}.app.workflow.checkout.StockAvailability;
import ${package}.app.inventory.InventoryAppService;
import ${package}.app.inventory.ReservationView;
import ${package}.app.inventory.ReserveStockCommand;
import ${package}.app.inventory.StockView;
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
        if (quantity <= 0) {
            throw new IllegalArgumentException("quantity must be positive");
        }
        StockView stock = inventoryAppService.getStock(sku);
        return new StockAvailability(
                stock.sku(),
                quantity,
                stock.available(),
                stock.available() >= quantity);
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
