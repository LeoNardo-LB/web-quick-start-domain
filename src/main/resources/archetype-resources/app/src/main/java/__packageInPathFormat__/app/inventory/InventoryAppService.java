package ${package}.app.inventory;

import ${package}.kernel.DomainException;
import ${package}.domain.inventory.OrderRef;
import ${package}.domain.inventory.Quantity;
import ${package}.domain.inventory.Sku;
import ${package}.domain.inventory.Stock;
import ${package}.domain.inventory.StockRepository;
import ${package}.domain.inventory.StockReservation;
import ${package}.domain.inventory.StockReservationRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Inventory use cases. Each public write method is one local transaction; callers may
 * join the transaction. Inventory never decides anything about orders.
 */
@Service
public class InventoryAppService {

    private final StockRepository stockRepository;
    private final StockReservationRepository reservationRepository;

    public InventoryAppService(
            StockRepository stockRepository, StockReservationRepository reservationRepository) {
        this.stockRepository = stockRepository;
        this.reservationRepository = reservationRepository;
    }

    /** 预占库存并保存库存与预占两个聚合；同一订单重复预占或库存不足时失败。 */
    @Transactional
    public ReservationView reserve(ReserveStockCommand command) {
        OrderRef orderRef = new OrderRef(command.orderId());
        Sku sku = new Sku(command.sku());
        Quantity quantity = new Quantity(command.quantity());

        if (reservationRepository.findByOrderRef(orderRef).isPresent()) {
            throw new DomainException("stock is already reserved for order " + orderRef.value());
        }

        Stock stock = findStock(sku);
        stock.reserve(quantity);
        StockReservation reservation = StockReservation.reserve(orderRef, sku, quantity);
        stockRepository.save(stock);
        reservationRepository.save(reservation);
        return ReservationView.from(reservation);
    }

    /** 确认预占：扣减库存并迁移预占状态；未知订单/非 RESERVED 状态失败。 */
    @Transactional
    public ReservationView confirm(String orderId) {
        StockReservation reservation = findReservation(new OrderRef(orderId));
        Stock stock = findStock(reservation.sku());
        stock.confirm(reservation.quantity());
        reservation.confirm();
        stockRepository.save(stock);
        reservationRepository.save(reservation);
        return ReservationView.from(reservation);
    }

    /** 释放预占：只减少 reserved；未知订单/非 RESERVED 状态失败。 */
    @Transactional
    public ReservationView release(String orderId) {
        StockReservation reservation = findReservation(new OrderRef(orderId));
        Stock stock = findStock(reservation.sku());
        stock.release(reservation.quantity());
        reservation.release();
        stockRepository.save(stock);
        reservationRepository.save(reservation);
        return ReservationView.from(reservation);
    }

    /** 只读查询预占快照；不存在时抛 DomainException。 */
    @Transactional(readOnly = true)
    public ReservationView getReservation(String orderId) {
        return ReservationView.from(findReservation(new OrderRef(orderId)));
    }

    /** 只读查询库存视图；未知 SKU 时抛 DomainException。 */
    @Transactional(readOnly = true)
    public StockView getStock(String sku) {
        return StockView.from(findStock(new Sku(sku)));
    }

    private Stock findStock(Sku sku) {
        return stockRepository.findById(sku)
                .orElseThrow(() -> new DomainException("unknown sku: " + sku.value()));
    }

    private StockReservation findReservation(OrderRef orderRef) {
        return reservationRepository.findByOrderRef(orderRef)
                .orElseThrow(() -> new DomainException("no stock reservation for order: " + orderRef.value()));
    }
}
