package org.smm.archetype.domain.order;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.math.BigDecimal;
import org.junit.jupiter.api.Test;
import org.smm.archetype.domain.DomainException;

class OrderTest {

    private static final CustomerId CUSTOMER = new CustomerId("customer-1");
    private static final Money TOTAL = new Money(new BigDecimal("100.00"), "CNY");

    @Test
    void placeCreatesCreatedOrder() {
        Order order = Order.place(CUSTOMER, TOTAL);

        assertThat(order.id()).isNotNull();
        assertThat(order.customerId()).isEqualTo(CUSTOMER);
        assertThat(order.total()).isEqualTo(TOTAL);
        assertThat(order.status()).isEqualTo(OrderStatus.CREATED);
    }

    @Test
    void payMovesCreatedOrderToPaid() {
        Order order = Order.place(CUSTOMER, TOTAL);

        order.pay();

        assertThat(order.status()).isEqualTo(OrderStatus.PAID);
    }

    @Test
    void cancelMovesCreatedOrderToCancelled() {
        Order order = Order.place(CUSTOMER, TOTAL);

        order.cancel();

        assertThat(order.status()).isEqualTo(OrderStatus.CANCELLED);
    }

    @Test
    void rejectsIllegalTransitions() {
        Order paid = Order.place(CUSTOMER, TOTAL);
        paid.pay();
        assertThatThrownBy(paid::pay).isInstanceOf(DomainException.class);
        assertThatThrownBy(paid::cancel).isInstanceOf(DomainException.class);

        Order cancelled = Order.place(CUSTOMER, TOTAL);
        cancelled.cancel();
        assertThatThrownBy(cancelled::pay).isInstanceOf(DomainException.class);
    }

    @Test
    void rejectsZeroTotalAndBlankCustomer() {
        assertThatThrownBy(() -> Order.place(CUSTOMER, new Money(new BigDecimal("0"), "CNY")))
                .isInstanceOf(DomainException.class);
        assertThatThrownBy(() -> new CustomerId("  "))
                .isInstanceOf(DomainException.class);
    }

    @Test
    void orderIdRejectsMalformedInput() {
        assertThatThrownBy(() -> OrderId.parse("not-a-uuid"))
                .isInstanceOf(IllegalArgumentException.class);
    }
}
