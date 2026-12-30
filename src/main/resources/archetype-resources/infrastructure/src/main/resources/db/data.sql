-- 示例 seed（SQLite）：可重复执行，启动时由 spring.sql.init.data-locations 加载。
INSERT OR IGNORE INTO stock (sku, on_hand, reserved) VALUES ('SKU-1', 10, 0);
