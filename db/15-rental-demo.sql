-- ============================================================
-- 15-rental-demo.sql  （可重复执行）
-- 租借演示数据：把适合按天租的物品开启租借，并设日租金 / 押金。
-- 目的：首页「可租借」筛选与卡片「可租 ¥X/天」角标有内容可展示。
-- 依赖：13-rental.sql（rent_enabled / rent_price / deposit_amount 字段）
-- ============================================================

UPDATE t_item SET rent_enabled = 1, rent_price = 12.00, deposit_amount = 150.00 WHERE item_id = 7;  -- 捷安特山地车
UPDATE t_item SET rent_enabled = 1, rent_price = 15.00, deposit_amount = 300.00 WHERE item_id = 3;  -- 索尼降噪耳机
UPDATE t_item SET rent_enabled = 1, rent_price = 5.00,  deposit_amount = 60.00  WHERE item_id = 19; -- 蓝牙音箱
UPDATE t_item SET rent_enabled = 1, rent_price = 2.00,  deposit_amount = 20.00  WHERE item_id = 49; -- 高等数学教材
UPDATE t_item SET rent_enabled = 1, rent_price = 8.00,  deposit_amount = 100.00 WHERE item_id = 5;  -- 宿舍小冰箱
UPDATE t_item SET rent_enabled = 1, rent_price = 20.00, deposit_amount = 500.00 WHERE item_id = 4;  -- iPad
UPDATE t_item SET rent_enabled = 1, rent_price = 6.00,  deposit_amount = 80.00  WHERE item_id = 20; -- 机械键盘
UPDATE t_item SET rent_enabled = 1, rent_price = 3.00,  deposit_amount = 30.00  WHERE item_id = 14; -- 迷你风扇
UPDATE t_item SET rent_enabled = 1, rent_price = 4.00,  deposit_amount = 20.00  WHERE item_id = 2;  -- 数据结构教材（原演示）

SELECT '15-rental-demo applied' AS result;
