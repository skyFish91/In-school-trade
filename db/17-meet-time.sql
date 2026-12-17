-- ============================================================================
--  面对面交付：约定碰头时间（可重复执行）
--  背景：去掉固定面交点/时段后，下单时仍需要能约定「什么时候碰头」，不再绑定管理员维护的时段
--  变更：t_order 追加 meet_time 约定碰头时间（选填，买家下单时填写，卖家交付时可补充/修改）
--  用法：mysql -uroot -p campus_transactions < 17-meet-time.sql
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

CALL sp_add_col('t_order', 'meet_time',
    'DATETIME NULL DEFAULT NULL COMMENT ''约定碰头时间（买卖双方协商，选填）''');

DROP PROCEDURE IF EXISTS `sp_add_col`;
SELECT '17-meet-time applied' AS result;
