package ${package}.app.workflow.checkout;

import ${package}.app.order.OrderView;

/** 编排层读模型：订单视图 + checkout 自己的预占快照。 */
public record CheckoutView(OrderView order, ReservationSnapshot reservation) {
}
