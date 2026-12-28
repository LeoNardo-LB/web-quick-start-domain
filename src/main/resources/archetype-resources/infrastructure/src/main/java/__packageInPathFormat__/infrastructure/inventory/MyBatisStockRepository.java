package ${package}.infrastructure.inventory;

import java.util.Optional;
import ${package}.domain.inventory.Sku;
import ${package}.domain.inventory.Stock;
import ${package}.domain.inventory.StockRepository;
import org.springframework.stereotype.Repository;

/** MyBatis adapter for the stock port. */
@Repository
public class MyBatisStockRepository implements StockRepository {

    private final StockMapper mapper;

    public MyBatisStockRepository(StockMapper mapper) {
        this.mapper = mapper;
    }

    @Override
    public Optional<Stock> findById(Sku sku) {
        return Optional.ofNullable(mapper.selectById(sku.value()))
                .map(row -> Stock.restore(new Sku(row.getSku()), row.getOnHand(), row.getReserved()));
    }

    @Override
    public void save(Stock stock) {
        StockRow row = new StockRow();
        row.setSku(stock.sku().value());
        row.setOnHand(stock.onHand());
        row.setReserved(stock.reserved());
        if (mapper.update(row) == 0) {
            // shortcut: update-then-insert is not concurrency-safe; add optimistic locking when writers compete.
            mapper.insert(row);
        }
    }
}
