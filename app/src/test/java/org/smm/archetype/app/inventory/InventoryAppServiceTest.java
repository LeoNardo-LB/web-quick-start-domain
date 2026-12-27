package org.smm.archetype.app.inventory;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.smm.archetype.domain.DomainException;
import org.smm.archetype.domain.inventory.OrderRef;
import org.smm.archetype.domain.inventory.Sku;
import org.smm.archetype.domain.inventory.Stock;
import org.smm.archetype.domain.inventory.StockRepository;
import org.smm.archetype.domain.inventory.StockReservation;
import org.smm.archetype.domain.inventory.StockReservationRepository;

class InventoryAppServiceTest {

    private InMemoryStockRepository stockRepository;
    private InMemoryReservationRepository reservationRepository;
    private InventoryAppService service;

    @BeforeEach
    void setUp() {
        stockRepository = new InMemoryStockRepository();
        reservationRepository = new InMemoryReservationRepository();
        stockRepository.save(Stock.of(new Sku("SKU-1"), 10));
        service = new InventoryAppService(stockRepository, reservationRepository);
    }

    @Test
    void reservesStockAndCreatesAReservation() {
        ReservationView view = service.reserve(new ReserveStockCommand("order-1", "SKU-1", 3));

        assertThat(view.status()).isEqualTo("RESERVED");
        assertThat(stockRepository.findById(new Sku("SKU-1")).orElseThrow().available()).isEqualTo(7);
        assertThat(reservationRepository.findByOrderRef(new OrderRef("order-1"))).isPresent();
    }

    @Test
    void insufficientStockLeavesEverythingUnchanged() {
        assertThatThrownBy(() -> service.reserve(new ReserveStockCommand("order-1", "SKU-1", 11)))
                .isInstanceOf(DomainException.class);

        assertThat(stockRepository.findById(new Sku("SKU-1")).orElseThrow().reserved()).isZero();
        assertThat(reservationRepository.findByOrderRef(new OrderRef("order-1"))).isEmpty();
    }

    @Test
    void rejectsASecondReservationForTheSameOrder() {
        service.reserve(new ReserveStockCommand("order-1", "SKU-1", 3));

        assertThatThrownBy(() -> service.reserve(new ReserveStockCommand("order-1", "SKU-1", 1)))
                .isInstanceOf(DomainException.class);
    }

    @Test
    void confirmTakesStockFromOnHand() {
        service.reserve(new ReserveStockCommand("order-1", "SKU-1", 3));

        ReservationView view = service.confirm("order-1");

        assertThat(view.status()).isEqualTo("CONFIRMED");
        Stock stock = stockRepository.findById(new Sku("SKU-1")).orElseThrow();
        assertThat(stock.onHand()).isEqualTo(7);
        assertThat(stock.reserved()).isZero();
    }

    @Test
    void releaseReturnsReservedStock() {
        service.reserve(new ReserveStockCommand("order-1", "SKU-1", 3));

        ReservationView view = service.release("order-1");

        assertThat(view.status()).isEqualTo("RELEASED");
        Stock stock = stockRepository.findById(new Sku("SKU-1")).orElseThrow();
        assertThat(stock.onHand()).isEqualTo(10);
        assertThat(stock.reserved()).isZero();
    }

    @Test
    void unknownOrderCannotBeConfirmed() {
        assertThatThrownBy(() -> service.confirm("missing-order"))
                .isInstanceOf(DomainException.class);
    }

    private static final class InMemoryStockRepository implements StockRepository {

        private final Map<Sku, Stock> stocks = new HashMap<>();

        @Override
        public Optional<Stock> findById(Sku sku) {
            return Optional.ofNullable(stocks.get(sku));
        }

        @Override
        public void save(Stock stock) {
            stocks.put(stock.sku(), stock);
        }
    }

    private static final class InMemoryReservationRepository implements StockReservationRepository {

        private final Map<OrderRef, StockReservation> reservations = new HashMap<>();

        @Override
        public Optional<StockReservation> findByOrderRef(OrderRef orderRef) {
            return Optional.ofNullable(reservations.get(orderRef));
        }

        @Override
        public void save(StockReservation reservation) {
            reservations.put(reservation.orderRef(), reservation);
        }
    }
}
