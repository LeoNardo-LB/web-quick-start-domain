package ${package}.domain.inventory;

import java.util.Optional;

public interface StockReservationRepository {

    Optional<StockReservation> findByOrderRef(OrderRef orderRef);

    void save(StockReservation reservation);
}
