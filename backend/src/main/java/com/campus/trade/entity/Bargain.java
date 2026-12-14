package com.campus.trade.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;
import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * 议价记录（t_bargain）
 */
@Data
@TableName("t_bargain")
public class Bargain {

    /** 议价主键 */
    @TableId(value = "bargain_id", type = IdType.AUTO)
    private Long bargainId;

    /** 所属会话 */
    private Long sessionId;

    /** 报价发起人 */
    private Long proposerId;

    /** 报价金额 */
    private BigDecimal price;

    /** 状态：0 待回应 1 已接受 2 已拒绝 3 已失效 */
    private Integer status;

    /** 报价有效期，超时自动失效 */
    private LocalDateTime expireAt;

    /** 创建时间 */
    private LocalDateTime createdAt;

}