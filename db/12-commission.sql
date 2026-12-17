-- ============================================================================
--  平台抽成增量迁移（可重复执行）
--  规则：订单「已完成」时，按 成交金额 × 费率 计算平台服务费；卖家实收 = 成交金额 - 服务费
--    费率由 backend/src/main/resources/application.yml 的 campus.commission.rate 配置（默认 5%）
--    仅在买家当面验货完好签收使订单进入已完成(3) 时结算；取消、拒收订单不抽成
--  只做记录与统计：不涉及钱包、余额、提现，买家仍按成交金额向卖家线下付款
--  变更：t_order 追加
--    1) commission_amount  平台服务费
--    2) seller_income      卖家实收
--  用法：mysql -uroot -p campus_transactions < 12-commission.sql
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

CALL sp_add_col('t_order', 'commission_amount',
    'DECIMAL(10,2) NOT NULL DEFAULT 0.00 COMMENT ''平台服务费（订单完成时按成交金额×费率计算）''');
CALL sp_add_col('t_order', 'seller_income',
    'DECIMAL(10,2) NOT NULL DEFAULT 0.00 COMMENT ''卖家实收（成交金额 - 平台服务费）''');

DROP PROCEDURE IF EXISTS `sp_add_col`;
SELECT '12-commission applied' AS result;
