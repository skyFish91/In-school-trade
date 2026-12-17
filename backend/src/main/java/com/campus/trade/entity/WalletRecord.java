package com.campus.trade.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * 钱包流水（t_wallet_record）：记录余额的每一次变动，正数入账、负数出账。
 */
@Data
@TableName("t_wallet_record")
public class WalletRecord {

    @TableId(value = "record_id", type = IdType.AUTO)
    private Long recordId;

    private Long userId;

    /** RECHARGE 充值 / RENT_PAY 租借支付 / RENT_REFUND 预付款退回 / DEPOSIT_REFUND 押金退回 / RENT_INCOME 租金收入 / OVERDUE_INCOME 逾期费收入 */
    private String type;

    /** 变动金额：正数入账，负数出账 */
    private BigDecimal amount;

    /** 变动后余额 */
    private BigDecimal balanceAfter;

    /** 关联业务ID（订单ID等） */
    private Long bizId;

    private String remark;

    private LocalDateTime createdAt;
}
