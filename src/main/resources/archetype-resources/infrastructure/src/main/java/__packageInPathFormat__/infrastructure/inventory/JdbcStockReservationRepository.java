package ${package}.infrastructure.inventory;

import java.util.Optional;
import ${package}.domain.inventory.OrderRef;
import ${package}.domain.inventory.Quantity;
import ${package}.domain.inventory.ReservationStatus;
import ${package}.domain.inventory.Sku;
import ${package}.domain.inventory.StockReservation;
import ${package}.domain.inventory.StockReservationRepository;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

@Repository
public class JdbcStockReservationRepository implements StockReservationRepository {

    private final JdbcClient jdbc;

    public JdbcStockReservationRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public Optional<StockReservation> findByOrderRef(OrderRef orderRef) {
        return jdbc.sql("""
                        SELECT order_id, sku, quantity, status
                        FROM stock_reservation
                        WHERE order_id = :orderId
                        """)
                .param("orderId", orderRef.value())
                .query((rs, rowNum) -> StockReservation.restore(
                        new OrderRef(rs.getString("order_id")),
                        new Sku(rs.getString("sku")),
                        new Quantity(rs.getInt("quantity")),
                        ReservationStatus.valueOf(rs.getString("status"))))
                .optional();
    }

    @Override
    public void save(StockReservation reservation) {
        int updated = jdbc.sql("""
                        UPDATE stock_reservation
                        SET sku = :sku, quantity = :quantity, status = :status
                        WHERE order_id = :orderId
                        """)
                .param("sku", reservation.sku().value())
                .param("quantity", reservation.quantity().value())
                .param("status", reservation.status().name())
                .param("orderId", reservation.orderRef().value())
                .update();

        if (updated == 0) {
            jdbc.sql("""
                            INSERT INTO stock_reservation (order_id, sku, quantity, status)
                            VALUES (:orderId, :sku, :quantity, :status)
                            """)
                    .param("orderId", reservation.orderRef().value())
                    .param("sku", reservation.sku().value())
                    .param("quantity", reservation.quantity().value())
                    .param("status", reservation.status().name())
                    .update();
        }
    }
}
