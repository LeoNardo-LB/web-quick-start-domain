package ${package}.infrastructure.order;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import org.junit.jupiter.api.Test;
import org.mybatis.spring.boot.test.autoconfigure.MybatisTest;
import ${package}.domain.order.CustomerId;
import ${package}.domain.order.Money;
import ${package}.domain.order.Order;
import ${package}.domain.order.OrderId;
import ${package}.domain.order.OrderRepository;
import ${package}.domain.order.OrderStatus;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.jdbc.Sql;

@MybatisTest
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@Import(MyBatisOrderRepository.class)
@TestPropertySource(properties = {
        "spring.datasource.url=jdbc:sqlite:target/${artifactId}-infra-test.db?foreign_keys=on&busy_timeout=5000&journal_mode=WAL",
        "spring.datasource.driver-class-name=org.sqlite.JDBC",
        "mybatis.mapper-locations=classpath:mapper/*.xml"
})
@Sql(scripts = {"classpath:db/schema.sql", "classpath:db/test-reset.sql"})
class MyBatisOrderRepositoryTest {

    @Autowired
    private OrderRepository repository;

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
        assertThat(repository.findById(OrderId.newId())).isEmpty();
    }

    private static Order newOrder() {
        return Order.place(new CustomerId("customer-1"), new Money(new BigDecimal("100.00"), "CNY"));
    }
}
