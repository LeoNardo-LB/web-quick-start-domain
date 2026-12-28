package ${package}.domain.inventory;

import java.util.Optional;

/** 预占聚合的仓储端口；实现见 infrastructure。 */
public interface StockReservationRepository {

    /** 按订单引用查预占；不存在时返回空。 */
    Optional<StockReservation> findByOrderRef(OrderRef orderRef);

    /** 保存预占；不存在则插入。 */
    void save(StockReservation reservation);
}
