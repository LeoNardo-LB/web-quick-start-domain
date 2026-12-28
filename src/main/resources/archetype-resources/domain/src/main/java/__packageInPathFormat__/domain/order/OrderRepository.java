package ${package}.domain.order;

import java.util.Optional;

/** Port: implementation lives in infrastructure. */
/** 订单聚合的仓储端口；实现见 infrastructure。 */
public interface OrderRepository {

    /** 按订单 ID 查订单；不存在时返回空。 */
    Optional<Order> findById(OrderId id);

    /** 保存订单聚合；不存在则插入。 */
    void save(Order order);
}
