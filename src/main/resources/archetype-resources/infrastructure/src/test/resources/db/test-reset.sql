-- 每个 @MybatisTest 方法前清空业务表，避免测试之间互相污染（SQLite）。
DELETE FROM stock_reservation;
DELETE FROM orders;
DELETE FROM stock;
