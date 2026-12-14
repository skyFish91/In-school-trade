package com.campus.trade.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;
import java.time.LocalDateTime;

/**
 * 封禁记录（t_ban_record）
 */
@Data
@TableName("t_ban_record")
public class BanRecord {

    /** 封禁记录主键 */
    @TableId(value = "ban_id", type = IdType.AUTO)
    private Long banId;

    /** 被封禁用户 */
    private Long userId;

    /** 类型：1 发布限制 2 交易限制 3 全站封禁 */
    private Integer banType;

    /** 封禁原因 */
    private String reason;

    /** 操作管理员 */
    private Long operatorId;

    /** 解封时间，NULL 表示永久 */
    private LocalDateTime expireAt;

    /** 状态：0 生效中 1 已解除 2 已过期 */
    private Integer status;

    /** 创建时间 */
    private LocalDateTime createdAt;

}