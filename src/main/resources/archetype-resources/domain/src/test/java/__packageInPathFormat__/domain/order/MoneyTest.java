package ${package}.domain.order;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.math.BigDecimal;
import org.junit.jupiter.api.Test;
import ${package}.kernel.DomainException;

class MoneyTest {

    @Test
    void normalisesToTwoDecimalsAndComparesByValue() {
        Money fromInteger = new Money(new BigDecimal("10"), "CNY");
        Money fromScale = new Money(new BigDecimal("10.00"), "CNY");

        assertThat(fromInteger).isEqualTo(fromScale);
        assertThat(fromInteger.amount()).isEqualByComparingTo("10.00");
    }

    @Test
    void rejectsInvalidValues() {
        assertThatThrownBy(() -> new Money(new BigDecimal("-1"), "CNY"))
                .isInstanceOf(DomainException.class);
        assertThatThrownBy(() -> new Money(new BigDecimal("1.234"), "CNY"))
                .isInstanceOf(DomainException.class);
        assertThatThrownBy(() -> new Money(new BigDecimal("1.00"), "cny"))
                .isInstanceOf(DomainException.class);
        assertThatThrownBy(() -> new Money(null, "CNY"))
                .isInstanceOf(DomainException.class);
    }

    @Test
    void acceptsZeroAndExactlyTwoDecimals() {
        Money zero = new Money(new BigDecimal("0.00"), "CNY");
        assertThat(zero.isPositive()).isFalse();

        Money cents = new Money(new BigDecimal("1.23"), "CNY");
        assertThat(cents.amount()).isEqualByComparingTo("1.23");
        assertThat(cents.isPositive()).isTrue();
    }

    @Test
    void rejectsNullCurrency() {
        assertThatThrownBy(() -> new Money(new BigDecimal("1.00"), null))
                .isInstanceOf(DomainException.class);
    }
}
