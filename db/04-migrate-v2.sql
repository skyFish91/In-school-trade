-- ============================================================================
--  迭代 2 / 迭代 3 数据库增量迁移（在既有库上执行，可重复运行）
--  对应变更：
--    1) t_order 追加 point_id / slot_id / bargain_id / swap_intent_id / give_item_id / pay_status
--    2) t_ticket 追加 content
--    3) 新建 t_notification（站内通知）
--    4) 生成未来 7 天自提时段（S07）
--  用法：mysql -uroot -p campus_transactions < 04-migrate-v2.sql
-- ============================================================================
USE `campus_transactions`;
SET NAMES utf8mb4;

DROP PROCEDURE IF EXISTS `sp_add_col`;
DELIMITER $$
CREATE PROCEDURE `sp_add_col`(IN p_table VARCHAR(64), IN p_col VARCHAR(64), IN p_ddl VARCHAR(255))
BEGIN
    IF NOT EXISTS(SELECT 1 FROM information_schema.columns
                  WHERE table_schema = DATABASE() AND table_name = p_table AND column_name = p_col) THEN
        SET @s = CONCAT('ALTER TABLE `', p_table, '` ADD COLUMN `', p_col, '` ', p_ddl);
        PREPARE st FROM @s; EXECUTE st; DEALLOCATE PREPARE st;
    END IF;
END$$
DELIMITER ;

CALL sp_add_col('t_order', 'point_id', 'BIGINT NULL DEFAULT NULL COMMENT ''约定自提点（下单时选定）''');
CALL sp_add_col('t_order', 'slot_id', 'BIGINT NULL DEFAULT NULL COMMENT ''约定自提时段''');
CALL sp_add_col('t_order', 'bargain_id', 'BIGINT NULL DEFAULT NULL COMMENT ''议价成交来源''');
CALL sp_add_col('t_order', 'swap_intent_id', 'BIGINT NULL DEFAULT NULL COMMENT ''换物意向来源''');
CALL sp_add_col('t_order', 'give_item_id', 'BIGINT NULL DEFAULT NULL COMMENT ''换物单中买家拿出的物品''');
CALL sp_add_col('t_order', 'pay_status', 'TINYINT NOT NULL DEFAULT 0 COMMENT ''差价结算状态：0 未结算 1 已结算''');
CALL sp_add_col('t_ticket', 'content', 'VARCHAR(1000) NULL DEFAULT NULL COMMENT ''问题描述''');

DROP PROCEDURE IF EXISTS `sp_add_col`;

CREATE TABLE IF NOT EXISTS `t_notification` (
  `notif_id` BIGINT NOT NULL AUTO_INCREMENT COMMENT '通知主键',
  `user_id` BIGINT NOT NULL COMMENT '接收人',
  `type` VARCHAR(24) NOT NULL COMMENT '类型：CHAT/BARGAIN/SWAP/TICKET/PICKUP/ORDER/SYSTEM',
  `title` VARCHAR(64) NOT NULL COMMENT '标题',
  `content` VARCHAR(300) NOT NULL COMMENT '正文',
  `link` VARCHAR(120) NULL DEFAULT NULL COMMENT '前端跳转地址',
  `read_flag` TINYINT NOT NULL DEFAULT 0 COMMENT '已读标记：0 未读 1 已读',
  `created_at` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  PRIMARY KEY (`notif_id`),
  KEY `idx_user_read` (`user_id`,`read_flag`),
  KEY `idx_user_created` (`user_id`,`created_at`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci COMMENT='站内通知';

-- ---------------------------------------------------------------------------
-- 生成未来 7 天自提时段：每个启用点位 3 个时段（10-12 / 14-16 / 18-20），容量 8
-- 唯一键 (point_id, slot_date, start_time) 保证幂等
-- ---------------------------------------------------------------------------
INSERT IGNORE INTO `t_pickup_slot` (`point_id`, `slot_date`, `start_time`, `end_time`, `capacity`, `used_count`)
SELECT p.point_id, DATE_ADD(CURDATE(), INTERVAL d.n DAY), t.s, t.e, 8, 0
FROM `t_pickup_point` p
         JOIN (SELECT 0 n UNION ALL SELECT 1 UNION ALL SELECT 2 UNION ALL SELECT 3
               UNION ALL SELECT 4 UNION ALL SELECT 5 UNION ALL SELECT 6) d
         JOIN (SELECT CAST('10:00:00' AS TIME) s, CAST('12:00:00' AS TIME) e
               UNION ALL SELECT CAST('14:00:00' AS TIME), CAST('16:00:00' AS TIME)
               UNION ALL SELECT CAST('18:00:00' AS TIME), CAST('20:00:00' AS TIME)) t
WHERE p.status = 1;

-- 让部分时段呈现「接近满员」，便于答辩演示容量校验
UPDATE `t_pickup_slot`
SET `used_count` = 7
WHERE `slot_date` = DATE_ADD(CURDATE(), INTERVAL 1 DAY)
  AND `start_time` = '10:00:00'
  AND `point_id` = (SELECT MIN(point_id) FROM `t_pickup_point`);

SELECT '迭代 2/3 迁移完成' AS msg,
       (SELECT COUNT(*) FROM `t_pickup_slot`) AS slots,
       (SELECT COUNT(*) FROM `t_notification`) AS notifs;
