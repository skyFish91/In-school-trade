package com.campus.trade.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;
import java.time.LocalDateTime;

/**
 * 投放凭证（t_delivery_record）
 */
@Data
@TableName("t_delivery_record")
public class DeliveryRecord {

    /** 凭证主键 */
    @TableId(value = "record_id", type = IdType.AUTO)
    private Long recordId;

    /** 一单一凭证 */
    private Long orderId;

    /** 投放点位 */
    private Long pointId;

    /** 现场照片 OSS 地址 */
    private String photoUrl;

    /** 照片水印时间 */
    private LocalDateTime watermarkTime;

    /** 照片水印定位 */
    private String watermarkLbs;

    /** 投放完成时间 */
    private LocalDateTime deliveredAt;

    /** 创建时间 */
    private LocalDateTime createdAt;

}