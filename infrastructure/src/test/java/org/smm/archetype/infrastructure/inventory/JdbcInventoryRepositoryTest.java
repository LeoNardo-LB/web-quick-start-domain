package org.smm.archetype.infrastructure.inventory;

import static org.assertj.core.api.Assertions.assertThat;

import java.sql.Connection;
import java.sql.SQLException;
import java.util.UUID;
import org.h2.jdbcx.JdbcDataSource;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.smm.archetype.domain.inventory.OrderRef;
import org.smm.archetype.domain.inventory.Quantity;
import org.smm.archetype.domain.inventory.ReservationStatus;
import org.smm.archetype.domain.inventory.Sku;
import org.smm.archetype.domain.inventory.Stock;
import org.smm.archetype.domain.inventory.StockReservation;
import org.springframework.core.io.ClassPathResource;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.jdbc.datasource.init.ScriptUtils;

class JdbcInventoryRepositoryTest {

    private static final Sku SKU = new Sku("SKU-1");
    private static final OrderRef ORDER = new OrderRef("order-1");

    private JdbcStockRepository stockRepository;
    private JdbcStockReservationRepository reservationRepository;

    @BeforeEach
    void setUp() throws SQLException {
        JdbcDataSource dataSource = new JdbcDataSource();
        dataSource.setURL("jdbc:h2:mem:inventory_" + UUID.randomUUID().toString().replace("-", "") + ";DB_CLOSE_DELAY=-1");
        dataSource.setUser("sa");
        try (Connection connection = dataSource.getConnection()) {
            ScriptUtils.executeSqlScript(connection, new ClassPathResource("db/schema.sql"));
        }
        JdbcClient jdbc = JdbcClient.create(dataSource);
        stockRepository = new JdbcStockRepository(jdbc);
        reservationRepository = new JdbcStockReservationRepository(jdbc);
    }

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
