package ${package}.domain.order;

/** 订单状态：CREATED 可支付或取消，PAID/CANCELLED 为终态。 */
public enum OrderStatus {
    CREATED,
    PAID,
    CANCELLED
}
