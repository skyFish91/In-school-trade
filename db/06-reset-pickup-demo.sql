-- ============================================================================
--  重置「买家验货签收」演示数据（可重复执行）
--
--  用途：frontend/shots.mjs 的 15b / 15c 会真的签收订单 5（电磁炉），
--        现场演示签收一次后同样需要复原。执行本脚本即可把订单退回「已交付待收货」，
--        取件码重新可用并自动续期 3 天。
--
--  前置：01-schema → 02-seed-dict → 03-seed-items → 05-seed-iter23 已执行
--  备注：这里直接用字面量而不走变量——库表是 utf8mb4_0900_ai_ci，
--        与会话变量的 utf8mb4_general_ci 比较会报 Illegal mix of collations。
-- ============================================================================
USE `campus_transactions`;

-- 1) 取件码恢复可用并续期
UPDATE `t_pickup_code`
SET `status` = 0, `used_at` = NULL, `expire_at` = DATE_ADD(NOW(), INTERVAL 3 DAY)
WHERE `order_id` = 5 AND `code` = '771204';

-- 2) 订单退回「已交付待收货」
UPDATE `t_order`
SET `status` = 2, `finished_at` = NULL, `updated_at` = NOW()
WHERE `order_id` = 5;

-- 3) 物品退回「已预定」
UPDATE `t_item`
SET `status` = 3
WHERE `item_id` = (SELECT `item_id` FROM (SELECT `item_id` FROM `t_order` WHERE `order_id` = 5) t);

-- 4) 撤销签收带来的信用加分，并删除对应记录
UPDATE `t_user` u
JOIN (
  SELECT `user_id`, SUM(`delta`) AS d
  FROM `t_credit_record`
  WHERE `source_type` = 'ORDER' AND `source_id` = 5
  GROUP BY `user_id`
) c ON c.`user_id` = u.`user_id`
SET u.`credit_score` = u.`credit_score` - c.d;

DELETE FROM `t_credit_record` WHERE `source_type` = 'ORDER' AND `source_id` = 5;

-- 5) 删除「签收完成」那一条流转记录
DELETE FROM `t_order_log` WHERE `order_id` = 5 AND `from_status` = 2 AND `to_status` = 3;

SELECT '买家验货签收演示数据已重置' AS msg,
       (SELECT `status` FROM `t_order` WHERE `order_id` = 5) AS order_status,
       (SELECT `code` FROM `t_pickup_code` WHERE `order_id` = 5) AS pickup_code,
       (SELECT `status` FROM `t_pickup_code` WHERE `order_id` = 5) AS code_status,
       (SELECT `expire_at` FROM `t_pickup_code` WHERE `order_id` = 5) AS code_expire;
