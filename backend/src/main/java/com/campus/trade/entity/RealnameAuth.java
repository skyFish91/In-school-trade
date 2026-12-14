package com.campus.trade.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;
import java.time.LocalDateTime;

/**
 * 实名认证申请（t_realname_auth）
 */
@Data
@TableName("t_realname_auth")
public class RealnameAuth {

    /** 认证申请主键 */
    @TableId(value = "auth_id", type = IdType.AUTO)
    private Long authId;

    /** 申请用户 */
    private Long userId;

    /** 申请学号 */
    private String studentNo;

    /** 真实姓名 */
    private String realName;

    /** 证件照 OSS 地址 */
    private String cardImageUrl;

    /** 状态：0 待审核 1 已通过 2 已驳回 */
    private Integer status;

    /** 驳回原因 */
    private String rejectReason;

    /** 审核管理员 */
    private Long auditorId;

    /** 审核时间 */
    private LocalDateTime auditedAt;

    /** 创建时间 */
    private LocalDateTime createdAt;

}