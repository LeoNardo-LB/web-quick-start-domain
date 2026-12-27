-- Demo seed for the zero-setup H2 database.
MERGE INTO stock (sku, on_hand, reserved) KEY (sku) VALUES ('SKU-1', 10, 0);
