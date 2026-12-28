package ${package}.domain.order;

import java.math.BigDecimal;
import java.math.RoundingMode;
import ${package}.kernel.DomainException;

/** 金额与币种：非负、最多两位小数、三位大写币种码。 */
public record Money(BigDecimal amount, String currency) {

    public Money {
        if (amount == null) {
            throw new DomainException("amount is required");
        }
        if (amount.signum() < 0) {
            throw new DomainException("amount must not be negative");
        }
        if (amount.stripTrailingZeros().scale() > 2) {
            throw new DomainException("amount must have at most 2 decimal places");
        }
        if (currency == null || !currency.matches("[A-Z]{3}")) {
            throw new DomainException("currency must be a 3-letter uppercase code");
        }
        amount = amount.setScale(2, RoundingMode.UNNECESSARY);
    }

    public boolean isPositive() {
        return amount.signum() > 0;
    }
}
