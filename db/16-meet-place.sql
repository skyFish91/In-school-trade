-- ============================================================================
--  面对面交付：约定碰头地点（可重复执行）
--  改造：不再设固定面交点/时段，买卖双方下单时选填「约定碰头地点」，也可自行协商校内任意地点
--  变更：
--    1) t_order 追加 meet_place  约定碰头地点（选填，最长 100 字）
--    2) t_delivery_record.point_id 改为可空（面对面交付不再绑定固定点位）
--  用法：mysql -uroot -p campus_transactions < 16-meet-place.sql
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

CALL sp_add_col('t_order', 'meet_place',
    'VARCHAR(100) NULL DEFAULT NULL COMMENT ''约定碰头地点（买卖双方协商，选填）''');

ALTER TABLE `t_delivery_record` MODIFY COLUMN `point_id` BIGINT NULL COMMENT '投放点位（面对面交付可为空）';

DROP PROCEDURE IF EXISTS `sp_add_col`;
SELECT '16-meet-place applied' AS result;
