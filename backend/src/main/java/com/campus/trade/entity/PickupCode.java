package com.campus.trade.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;
import java.time.LocalDateTime;

/**
 * 取件码（t_pickup_code）
 */
@Data
@TableName("t_pickup_code")
public class PickupCode {

    /** 取件码主键 */
    @TableId(value = "code_id", type = IdType.AUTO)
    private Long codeId;

    /** 一单一个取件码 */
    private Long orderId;

    /** 6-8 位取件码，全局唯一 */
    private String code;

    /** 状态：0 未使用 1 已核销 2 已过期 3 已作废 */
    private Integer status;

    /** 下发时间 */
    private LocalDateTime issuedAt;

    /** 过期时间，默认 72 小时 */
    private LocalDateTime expireAt;

    /** 核销时间 */
    private LocalDateTime usedAt;

    /** 核销操作人 */
    private Long usedBy;

    /** 核销方式：1 历史买家自助验货签收 2 卖家输码确认完成（原管理员核销已停用） */
    private Integer usedWay;

    /** 创建时间 */
    private LocalDateTime createdAt;

}