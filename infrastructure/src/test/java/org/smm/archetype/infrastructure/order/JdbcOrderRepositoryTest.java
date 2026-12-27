package org.smm.archetype.infrastructure.order;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.sql.Connection;
import java.sql.SQLException;
import java.util.UUID;
import org.h2.jdbcx.JdbcDataSource;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.smm.archetype.domain.order.CustomerId;
import org.smm.archetype.domain.order.Money;
import org.smm.archetype.domain.order.Order;
import org.smm.archetype.domain.order.OrderStatus;
import org.springframework.core.io.ClassPathResource;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.jdbc.datasource.init.ScriptUtils;

class JdbcOrderRepositoryTest {

    private JdbcOrderRepository repository;

    @BeforeEach
    void setUp() throws SQLException {
        JdbcDataSource dataSource = new JdbcDataSource();
        dataSource.setURL("jdbc:h2:mem:orders_" + UUID.randomUUID().toString().replace("-", "") + ";DB_CLOSE_DELAY=-1");
        dataSource.setUser("sa");
        try (Connection connection = dataSource.getConnection()) {
            ScriptUtils.executeSqlScript(connection, new ClassPathResource("db/schema.sql"));
        }
        repository = new JdbcOrderRepository(JdbcClient.create(dataSource));
    }

    @Test
    void savesAndReadsOrder() {
        Order order = newOrder();

        repository.save(order);

        Order loaded = repository.findById(order.id()).orElseThrow();
        assertThat(loaded.id()).isEqualTo(order.id());
        assertThat(loaded.customerId()).isEqualTo(order.customerId());
        assertThat(loaded.total()).isEqualTo(order.total());
        assertThat(loaded.status()).isEqualTo(OrderStatus.CREATED);
    }

    @Test
    void updatesExistingRowOnSecondSave() {
        Order order = newOrder();
        repository.save(order);
        order.pay();

        repository.save(order);

        assertThat(repository.findById(order.id()).orElseThrow().status()).isEqualTo(OrderStatus.PAID);
    }

    @Test
    void returnsEmptyWhenOrderDoesNotExist() {
        assertThat(repository.findById(Order.place(new CustomerId("c"), new Money(new BigDecimal("1"), "CNY")).id()))
                .isEmpty();
    }

    private static Order newOrder() {
        return Order.place(new CustomerId("customer-1"), new Money(new BigDecimal("100.00"), "CNY"));
    }
}
