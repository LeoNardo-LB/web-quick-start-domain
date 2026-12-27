package ${package}.domain.inventory;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.Test;
import ${package}.kernel.DomainException;

class StockTest {

    private static final Sku SKU = new Sku("SKU-1");

    @Test
    void reserveThenConfirmMovesOnHand() {
        Stock stock = Stock.of(SKU, 10);

        stock.reserve(new Quantity(3));
        assertThat(stock.available()).isEqualTo(7);
        assertThat(stock.reserved()).isEqualTo(3);

        stock.confirm(new Quantity(3));
        assertThat(stock.onHand()).isEqualTo(7);
        assertThat(stock.reserved()).isZero();
    }

    @Test
    void releaseReturnsReservedQuantity() {
        Stock stock = Stock.of(SKU, 10);
        stock.reserve(new Quantity(4));

        stock.release(new Quantity(4));

        assertThat(stock.available()).isEqualTo(10);
        assertThat(stock.reserved()).isZero();
    }

    @Test
    void rejectsOverReservationAndInvalidOperations() {
        Stock stock = Stock.of(SKU, 2);

        assertThatThrownBy(() -> stock.reserve(new Quantity(3))).isInstanceOf(DomainException.class);
        assertThat(stock.available()).isEqualTo(2);

        assertThatThrownBy(() -> stock.confirm(new Quantity(1))).isInstanceOf(DomainException.class);
        assertThatThrownBy(() -> stock.release(new Quantity(1))).isInstanceOf(DomainException.class);
    }

    @Test
    void rejectsInvalidRestoredState() {
        assertThatThrownBy(() -> Stock.restore(SKU, 2, 3)).isInstanceOf(DomainException.class);
        assertThatThrownBy(() -> Stock.of(SKU, -1)).isInstanceOf(DomainException.class);
    }

    @Test
    void restoreAndEmptyStockExposeTheirState() {
        Stock restored = Stock.restore(SKU, 10, 3);
        assertThat(restored.sku()).isEqualTo(SKU);
        assertThat(restored.onHand()).isEqualTo(10);
        assertThat(restored.reserved()).isEqualTo(3);
        assertThat(restored.available()).isEqualTo(7);

        Stock empty = Stock.of(SKU, 0);
        assertThat(empty.onHand()).isZero();
        assertThat(empty.reserved()).isZero();
        assertThat(empty.available()).isZero();
    }

    @Test
    void reserveAndConfirmAcceptExactBoundaries() {
        Stock stock = Stock.of(SKU, 2);
        stock.reserve(new Quantity(2));
        assertThat(stock.available()).isZero();

        stock.confirm(new Quantity(2));
        assertThat(stock.onHand()).isZero();
        assertThat(stock.reserved()).isZero();
    }

    @Test
    void rejectsNegativeReservedState() {
        assertThatThrownBy(() -> Stock.restore(SKU, 1, -1)).isInstanceOf(DomainException.class);
        assertThatThrownBy(() -> Stock.restore(SKU, 0, 1)).isInstanceOf(DomainException.class);
    }
}
