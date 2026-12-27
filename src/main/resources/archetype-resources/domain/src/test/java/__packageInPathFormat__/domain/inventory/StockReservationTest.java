package ${package}.domain.inventory;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.Test;
import ${package}.kernel.DomainException;

class StockReservationTest {

    private static final OrderRef ORDER = new OrderRef("order-1");

    @Test
    void reservationCanBeConfirmedOnce() {
        StockReservation reservation = StockReservation.reserve(ORDER, new Sku("SKU-1"), new Quantity(2));
        assertThat(reservation.status()).isEqualTo(ReservationStatus.RESERVED);

        reservation.confirm();

        assertThat(reservation.status()).isEqualTo(ReservationStatus.CONFIRMED);
        assertThatThrownBy(reservation::confirm).isInstanceOf(DomainException.class);
        assertThatThrownBy(reservation::release).isInstanceOf(DomainException.class);
    }

    @Test
    void reservationCanBeReleasedOnce() {
        StockReservation reservation = StockReservation.reserve(ORDER, new Sku("SKU-1"), new Quantity(2));

        reservation.release();

        assertThat(reservation.status()).isEqualTo(ReservationStatus.RELEASED);
        assertThatThrownBy(reservation::confirm).isInstanceOf(DomainException.class);
    }

    @Test
    void identifiersAndQuantityAreValidated() {
        assertThatThrownBy(() -> new Sku(" ")).isInstanceOf(DomainException.class);
        assertThatThrownBy(() -> new OrderRef("")).isInstanceOf(DomainException.class);
        assertThatThrownBy(() -> new Quantity(0)).isInstanceOf(DomainException.class);
    }

    @Test
    void restoreExposesPersistedState() {
        StockReservation reservation = StockReservation.restore(
                ORDER, new Sku("SKU-1"), new Quantity(2), ReservationStatus.CONFIRMED);

        assertThat(reservation.orderRef()).isEqualTo(ORDER);
        assertThat(reservation.sku()).isEqualTo(new Sku("SKU-1"));
        assertThat(reservation.quantity()).isEqualTo(new Quantity(2));
        assertThat(reservation.status()).isEqualTo(ReservationStatus.CONFIRMED);
    }

    @Test
    void identifierBoundariesAreEnforced() {
        String max = "x".repeat(64);
        assertThat(new Sku("  " + max + "  ").value()).isEqualTo(max);
        assertThat(new OrderRef(max).value()).isEqualTo(max);

        assertThatThrownBy(() -> new Sku(null)).isInstanceOf(DomainException.class);
        assertThatThrownBy(() -> new OrderRef(null)).isInstanceOf(DomainException.class);
        assertThatThrownBy(() -> new Sku("x".repeat(65))).isInstanceOf(DomainException.class);
        assertThatThrownBy(() -> new OrderRef("x".repeat(65))).isInstanceOf(DomainException.class);
        assertThatThrownBy(() -> new Quantity(-1)).isInstanceOf(DomainException.class);
    }
}
