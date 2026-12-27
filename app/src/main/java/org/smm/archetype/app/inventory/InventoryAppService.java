package org.smm.archetype.app.inventory;

import org.smm.archetype.domain.DomainException;
import org.smm.archetype.domain.inventory.OrderRef;
import org.smm.archetype.domain.inventory.Quantity;
import org.smm.archetype.domain.inventory.Sku;
import org.smm.archetype.domain.inventory.Stock;
import org.smm.archetype.domain.inventory.StockRepository;
import org.smm.archetype.domain.inventory.StockReservation;
import org.smm.archetype.domain.inventory.StockReservationRepository;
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

    @Transactional(readOnly = true)
    public ReservationView getReservation(String orderId) {
        return ReservationView.from(findReservation(new OrderRef(orderId)));
    }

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
