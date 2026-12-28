package ${package}.domain.inventory;

import ${package}.kernel.DomainException;

/** SKU 标识：非空、去空白后最多 64 个字符。 */
public record Sku(String value) {

    public Sku {
        if (value == null || value.isBlank()) {
            throw new DomainException("sku is required");
        }
        value = value.strip();
        if (value.length() > 64) {
            throw new DomainException("sku must be at most 64 characters");
        }
    }
}
