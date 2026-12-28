-- Demo schema (H2). Swap types / dialect when you move to another database.
CREATE TABLE IF NOT EXISTS orders (
    id VARCHAR(36) PRIMARY KEY,
    customer_id VARCHAR(64) NOT NULL,
    amount NUMERIC(19, 2) NOT NULL CHECK (amount > 0),
    currency VARCHAR(3) NOT NULL,
    status VARCHAR(16) NOT NULL CHECK (status IN ('CREATED', 'PAID', 'CANCELLED'))
);

-- Inventory context. No FK to orders on purpose: contexts meet through IDs, not shared tables.
CREATE TABLE IF NOT EXISTS stock (
    sku VARCHAR(64) PRIMARY KEY,
    on_hand INT NOT NULL CHECK (on_hand >= 0),
    reserved INT NOT NULL CHECK (reserved >= 0),
    CHECK (reserved <= on_hand)
);

CREATE TABLE IF NOT EXISTS stock_reservation (
    order_id VARCHAR(36) PRIMARY KEY,
    sku VARCHAR(64) NOT NULL REFERENCES stock(sku),
    quantity INT NOT NULL CHECK (quantity > 0),
    status VARCHAR(16) NOT NULL CHECK (status IN ('RESERVED', 'CONFIRMED', 'RELEASED'))
);