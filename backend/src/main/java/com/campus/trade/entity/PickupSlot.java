package com.campus.trade.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;

/**
 * 自提时段（t_pickup_slot）
 */
@Data
@TableName("t_pickup_slot")
public class PickupSlot {

    /** 时段主键 */
    @TableId(value = "slot_id", type = IdType.AUTO)
    private Long slotId;

    /** 所属点位 */
    private Long pointId;

    /** 时段日期 */
    private LocalDate slotDate;

    /** 开始时间 */
    private LocalTime startTime;

    /** 结束时间 */
    private LocalTime endTime;

    /** 容量上限 */
    private Integer capacity;

    /** 已占用数 */
    private Integer usedCount;

    /** 乐观锁版本号 */
    private Integer version;

    /** 创建时间 */
    private LocalDateTime createdAt;

}