package ${package}.domain.inventory;

import java.util.Optional;

/** 库存聚合的仓储端口；实现见 infrastructure。 */
public interface StockRepository {

    /** 按 SKU 查库存；不存在时返回空。 */
    Optional<Stock> findById(Sku sku);

    /** 保存库存聚合；不存在则插入。 */
    void save(Stock stock);
}
