package org.smm.archetype.domain.inventory;

import java.util.Optional;

public interface StockRepository {

    Optional<Stock> findById(Sku sku);

    void save(Stock stock);
}
