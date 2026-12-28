package ${package}.infrastructure.inventory;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.mybatis.spring.boot.test.autoconfigure.MybatisTest;
import ${package}.domain.inventory.OrderRef;
import ${package}.domain.inventory.Quantity;
import ${package}.domain.inventory.ReservationStatus;
import ${package}.domain.inventory.Sku;
import ${package}.domain.inventory.Stock;
import ${package}.domain.inventory.StockRepository;
import ${package}.domain.inventory.StockReservation;
import ${package}.domain.inventory.StockReservationRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.jdbc.Sql;

@MybatisTest
@Import({MyBatisStockRepository.class, MyBatisStockReservationRepository.class})
@TestPropertySource(properties = "mybatis.mapper-locations=classpath:mapper/*.xml")
@Sql(scripts = "classpath:db/schema.sql")
class MyBatisInventoryRepositoryTest {

    private static final Sku SKU = new Sku("SKU-1");
    private static final OrderRef ORDER = new OrderRef("order-1");

    @Autowired
    private StockRepository stockRepository;

    @Autowired
    private StockReservationRepository reservationRepository;

    @Test
    void savesInsertsAndUpdatesStock() {
        stockRepository.save(Stock.of(SKU, 10));
        assertThat(stockRepository.findById(SKU).orElseThrow().onHand()).isEqualTo(10);

        Stock stock = stockRepository.findById(SKU).orElseThrow();
        stock.reserve(new Quantity(3));
        stockRepository.save(stock);

        Stock loaded = stockRepository.findById(SKU).orElseThrow();
        assertThat(loaded.reserved()).isEqualTo(3);
        assertThat(loaded.available()).isEqualTo(7);
    }

    @Test
    void returnsEmptyForMissingStock() {
        assertThat(stockRepository.findById(new Sku("missing"))).isEmpty();
    }

    @Test
    void savesInsertsAndUpdatesReservation() {
        stockRepository.save(Stock.of(SKU, 10));
        reservationRepository.save(StockReservation.reserve(ORDER, SKU, new Quantity(2)));
        assertThat(reservationRepository.findByOrderRef(ORDER).orElseThrow().status())
                .isEqualTo(ReservationStatus.RESERVED);

        StockReservation reservation = reservationRepository.findByOrderRef(ORDER).orElseThrow();
        reservation.confirm();
        reservationRepository.save(reservation);

        assertThat(reservationRepository.findByOrderRef(ORDER).orElseThrow().status())
                .isEqualTo(ReservationStatus.CONFIRMED);
    }

    @Test
    void returnsEmptyForMissingReservation() {
        assertThat(reservationRepository.findByOrderRef(new OrderRef("missing"))).isEmpty();
    }
}
