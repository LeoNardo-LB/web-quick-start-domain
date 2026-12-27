package org.smm.archetype.domain.inventory;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.Test;
import org.smm.archetype.domain.DomainException;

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
}
