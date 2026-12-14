package com.campus.trade.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;
import java.time.LocalDateTime;

/**
 * 标签字典（t_tag）
 */
@Data
@TableName("t_tag")
public class Tag {

    /** 标签主键 */
    @TableId(value = "tag_id", type = IdType.AUTO)
    private Long tagId;

    /** 标签名 */
    private String name;

    /** 被引用次数，用于热词排序 */
    private Integer refCount;

    /** 创建时间 */
    private LocalDateTime createdAt;

}