package ${package}.domain.order;

import java.util.Objects;
import java.util.UUID;

/** 订单标识；对外用 UUID 字符串，解析失败抛 IllegalArgumentException。 */
public record OrderId(UUID value) {

    public OrderId {
        Objects.requireNonNull(value, "orderId");
    }

    public static OrderId newId() {
        return new OrderId(UUID.randomUUID());
    }

    /** 解析 UUID 字符串；格式非法时抛 IllegalArgumentException（adapter 映射 400）。 */
    public static OrderId parse(String value) {
        try {
            return new OrderId(UUID.fromString(value));
        } catch (IllegalArgumentException | NullPointerException e) {
            throw new IllegalArgumentException("invalid orderId: " + value, e);
        }
    }

    @Override
    public String toString() {
        return value.toString();
    }
}
