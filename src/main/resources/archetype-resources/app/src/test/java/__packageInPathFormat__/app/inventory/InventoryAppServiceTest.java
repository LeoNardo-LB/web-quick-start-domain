package ${package}.app.inventory;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import ${package}.kernel.DomainException;
import ${package}.domain.inventory.OrderRef;
import ${package}.domain.inventory.Sku;
import ${package}.domain.inventory.Stock;
import ${package}.domain.inventory.StockRepository;
import ${package}.domain.inventory.StockReservation;
import ${package}.domain.inventory.StockReservationRepository;

class InventoryAppServiceTest {

    private InMemoryStockRepository stockRepository;
    private InMemoryReservationRepository reservationRepository;
    private InventoryAppService service;

    @BeforeEach
    void setUp() {
        stockRepository = new InMemoryStockRepository();
        reservationRepository = new InMemoryReservationRepository();
        stockRepository.save(Stock.of(new Sku("SKU-1"), 10));
        stockRepository.saves = 0;
        service = new InventoryAppService(stockRepository, reservationRepository);
    }

    @Test
    void reservesStockAndCreatesAReservation() {
        ReservationView view = service.reserve(new ReserveStockCommand("order-1", "SKU-1", 3));

        assertThat(view.status()).isEqualTo("RESERVED");
        assertThat(stockRepository.findById(new Sku("SKU-1")).orElseThrow().available()).isEqualTo(7);
        assertThat(reservationRepository.findByOrderRef(new OrderRef("order-1"))).isPresent();
        assertThat(stockRepository.saves).isEqualTo(1);
        assertThat(reservationRepository.saves).isEqualTo(1);
    }

    @Test
    void insufficientStockLeavesEverythingUnchanged() {
        assertThatThrownBy(() -> service.reserve(new ReserveStockCommand("order-1", "SKU-1", 11)))
                .isInstanceOf(DomainException.class);

        assertThat(stockRepository.findById(new Sku("SKU-1")).orElseThrow().reserved()).isZero();
        assertThat(reservationRepository.findByOrderRef(new OrderRef("order-1"))).isEmpty();
        assertThat(stockRepository.saves).isZero();
        assertThat(reservationRepository.saves).isZero();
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
        assertThat(stockRepository.saves).isEqualTo(2);
        assertThat(reservationRepository.saves).isEqualTo(2);
    }

    @Test
    void releaseReturnsReservedStock() {
        service.reserve(new ReserveStockCommand("order-1", "SKU-1", 3));

        ReservationView view = service.release("order-1");

        assertThat(view.status()).isEqualTo("RELEASED");
        Stock stock = stockRepository.findById(new Sku("SKU-1")).orElseThrow();
        assertThat(stock.onHand()).isEqualTo(10);
        assertThat(stock.reserved()).isZero();
        assertThat(stockRepository.saves).isEqualTo(2);
        assertThat(reservationRepository.saves).isEqualTo(2);
    }

    @Test
    void unknownOrderCannotBeConfirmed() {
        assertThatThrownBy(() -> service.confirm("missing-order"))
                .isInstanceOf(DomainException.class);
    }

    @Test
    void readsViewsWithoutSaving() {
        service.reserve(new ReserveStockCommand("order-1", "SKU-1", 3));
        int stockSaves = stockRepository.saves;
        int reservationSaves = reservationRepository.saves;

        StockView stock = service.getStock("SKU-1");
        ReservationView reservation = service.getReservation("order-1");

        assertThat(stock.sku()).isEqualTo("SKU-1");
        assertThat(stock.onHand()).isEqualTo(10);
        assertThat(stock.reserved()).isEqualTo(3);
        assertThat(stock.available()).isEqualTo(7);
        assertThat(reservation.orderId()).isEqualTo("order-1");
        assertThat(reservation.sku()).isEqualTo("SKU-1");
        assertThat(reservation.quantity()).isEqualTo(3);
        assertThat(reservation.status()).isEqualTo("RESERVED");
        assertThat(stockRepository.saves).isEqualTo(stockSaves);
        assertThat(reservationRepository.saves).isEqualTo(reservationSaves);
    }

    @Test
    void reportsUnknownSku() {
        assertThatThrownBy(() -> service.getStock("missing-sku"))
                .isInstanceOf(DomainException.class);
    }

    private static final class InMemoryStockRepository implements StockRepository {

        private final Map<Sku, Stock> stocks = new HashMap<>();
        private int saves;

        @Override
        public Optional<Stock> findById(Sku sku) {
            return Optional.ofNullable(stocks.get(sku));
        }

        @Override
        public void save(Stock stock) {
            saves++;
            stocks.put(stock.sku(), stock);
        }
    }

    private static final class InMemoryReservationRepository implements StockReservationRepository {

        private final Map<OrderRef, StockReservation> reservations = new HashMap<>();
        private int saves;

        @Override
        public Optional<StockReservation> findByOrderRef(OrderRef orderRef) {
            return Optional.ofNullable(reservations.get(orderRef));
        }

        @Override
        public void save(StockReservation reservation) {
            saves++;
            reservations.put(reservation.orderRef(), reservation);
        }
    }
}