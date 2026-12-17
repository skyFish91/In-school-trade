-- ============================================================================
--  物品租借增量迁移（可重复执行）
--  规则：
--    1) 卖家发布物品时可勾选「支持租借」，设置日租金 rent_price、押金 deposit_amount；
--       原售价保留，物品既可出售也可出租。
--    2) 买家在物品详情页选择租期（1-30 天）提交租借申请：订单 trade_type = 4（物品租借），
--       amount = 日租金 × 租期（租金合计），不包含押金；deposit_amount 为押金快照。
--    3) 流程复用现有面对面签收：签收完好后订单进入「租借中(6)」，物品状态置为「租借中(7)」，
--       rent_due_date = 起租日 + 租期；买家点「归还」进入「待归还确认(7)」，
--       卖家确认收回后订单完成(3)，物品回到在售(2)，押金退还 = 押金 - 逾期费。
--    4) 逾期费 = 逾期天数 × 日租金，封顶押金；平台服务费按租金合计结算（押金不计入抽成）。
--  变更：t_item 追加 rent_enabled / rent_price / deposit_amount
--        t_order 追加 rent_days / rent_price / deposit_amount / rent_due_date /
--                    return_applied_at / returned_at / overdue_days / overdue_fee / deposit_refund
--  用法：mysql -uroot -p campus_transactions < 13-rental.sql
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

-- 物品：租借配置
CALL sp_add_col('t_item', 'rent_enabled',
    'TINYINT NOT NULL DEFAULT 0 COMMENT ''是否支持租借：0 否 1 是''');
CALL sp_add_col('t_item', 'rent_price',
    'DECIMAL(10,2) NULL DEFAULT NULL COMMENT ''日租金（元/天）''');
CALL sp_add_col('t_item', 'deposit_amount',
    'DECIMAL(10,2) NULL DEFAULT NULL COMMENT ''租借押金（元）''');

-- 订单：租借快照与归还结算
CALL sp_add_col('t_order', 'rent_days',
    'INT NULL DEFAULT NULL COMMENT ''租借天数''');
CALL sp_add_col('t_order', 'rent_price',
    'DECIMAL(10,2) NULL DEFAULT NULL COMMENT ''日租金快照（元/天）''');
CALL sp_add_col('t_order', 'deposit_amount',
    'DECIMAL(10,2) NOT NULL DEFAULT 0.00 COMMENT ''押金快照（元）''');
CALL sp_add_col('t_order', 'rent_due_date',
    'DATE NULL DEFAULT NULL COMMENT ''应归还日期（起租日 + 租期）''');
CALL sp_add_col('t_order', 'return_applied_at',
    'DATETIME NULL DEFAULT NULL COMMENT ''买家申请归还时间''');
CALL sp_add_col('t_order', 'returned_at',
    'DATETIME NULL DEFAULT NULL COMMENT ''卖家确认收回时间''');
CALL sp_add_col('t_order', 'overdue_days',
    'INT NULL DEFAULT NULL COMMENT ''逾期天数''');
CALL sp_add_col('t_order', 'overdue_fee',
    'DECIMAL(10,2) NULL DEFAULT NULL COMMENT ''逾期费（从押金扣除，封顶押金）''');
CALL sp_add_col('t_order', 'deposit_refund',
    'DECIMAL(10,2) NULL DEFAULT NULL COMMENT ''实际退还押金''');

DROP PROCEDURE IF EXISTS `sp_add_col`;
SELECT '13-rental applied' AS result;
