package ${package}.app.order;

/** 订单不存在；adapter 的 ApiExceptionHandler 将其映射为 404。 */
public class OrderNotFoundException extends RuntimeException {

    public OrderNotFoundException(String orderId) {
        super("order not found: " + orderId);
    }
}
