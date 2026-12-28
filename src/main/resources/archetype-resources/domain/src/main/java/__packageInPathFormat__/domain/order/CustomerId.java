package ${package}.domain.order;

import ${package}.kernel.DomainException;

/** 客户标识：非空、去空白后最多 64 个字符。 */
public record CustomerId(String value) {

    public CustomerId {
        if (value == null || value.isBlank()) {
            throw new DomainException("customerId is required");
        }
        value = value.strip();
        if (value.length() > 64) {
            throw new DomainException("customerId must be at most 64 characters");
        }
    }
}
