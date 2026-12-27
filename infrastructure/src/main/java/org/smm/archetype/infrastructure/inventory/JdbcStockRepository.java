package org.smm.archetype.infrastructure.inventory;

import java.util.Optional;
import org.smm.archetype.domain.inventory.Sku;
import org.smm.archetype.domain.inventory.Stock;
import org.smm.archetype.domain.inventory.StockRepository;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

@Repository
public class JdbcStockRepository implements StockRepository {

    private final JdbcClient jdbc;

    public JdbcStockRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public Optional<Stock> findById(Sku sku) {
        return jdbc.sql("""
                        SELECT sku, on_hand, reserved
                        FROM stock
                        WHERE sku = :sku
                        """)
                .param("sku", sku.value())
                .query((rs, rowNum) -> Stock.restore(
                        new Sku(rs.getString("sku")),
                        rs.getInt("on_hand"),
                        rs.getInt("reserved")))
                .optional();
    }

    @Override
    public void save(Stock stock) {
        int updated = jdbc.sql("""
                        UPDATE stock
                        SET on_hand = :onHand, reserved = :reserved
                        WHERE sku = :sku
                        """)
                .param("onHand", stock.onHand())
                .param("reserved", stock.reserved())
                .param("sku", stock.sku().value())
                .update();

        if (updated == 0) {
            // shortcut: update-then-insert is not concurrency-safe; add optimistic locking when writers compete.
            jdbc.sql("""
                            INSERT INTO stock (sku, on_hand, reserved)
                            VALUES (:sku, :onHand, :reserved)
                            """)
                    .param("sku", stock.sku().value())
                    .param("onHand", stock.onHand())
                    .param("reserved", stock.reserved())
                    .update();
        }
    }
}
