package ${package}.infrastructure.inventory;

import java.util.Optional;
import ${package}.domain.inventory.OrderRef;
import ${package}.domain.inventory.Quantity;
import ${package}.domain.inventory.ReservationStatus;
import ${package}.domain.inventory.Sku;
import ${package}.domain.inventory.StockReservation;
import ${package}.domain.inventory.StockReservationRepository;
import org.springframework.stereotype.Repository;

/** MyBatis adapter for the stock-reservation port. */
@Repository
public class MyBatisStockReservationRepository implements StockReservationRepository {

    private final StockReservationMapper mapper;

    public MyBatisStockReservationRepository(StockReservationMapper mapper) {
        this.mapper = mapper;
    }

    @Override
    public Optional<StockReservation> findByOrderRef(OrderRef orderRef) {
        return Optional.ofNullable(mapper.selectByOrderRef(orderRef.value()))
                .map(row -> StockReservation.restore(
                        new OrderRef(row.getOrderId()),
                        new Sku(row.getSku()),
                        new Quantity(row.getQuantity()),
                        ReservationStatus.valueOf(row.getStatus())));
    }

    @Override
    public void save(StockReservation reservation) {
        StockReservationRow row = new StockReservationRow();
        row.setOrderId(reservation.orderRef().value());
        row.setSku(reservation.sku().value());
        row.setQuantity(reservation.quantity().value());
        row.setStatus(reservation.status().name());
        if (mapper.update(row) == 0) {
            // shortcut: update-then-insert is not concurrency-safe; add optimistic locking when writers compete.
            mapper.insert(row);
        }
    }
}
