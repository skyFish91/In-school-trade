package com.campus.trade.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;
import java.time.LocalDateTime;

/**
 * 系统公告（t_announcement）
 */
@Data
@TableName("t_announcement")
public class Announcement {

    /** 公告主键 */
    @TableId(value = "ann_id", type = IdType.AUTO)
    private Long annId;

    /** 标题 */
    private String title;

    /** 正文 */
    private String content;

    /** 投放范围：ALL / BUYER / SELLER */
    private String scope;

    /** 是否置顶：0 否 1 是 */
    private Integer topFlag;

    /** 发布时间 */
    private LocalDateTime publishAt;

    /** 状态：0 草稿 1 已发布 2 已下架 */
    private Integer status;

    /** 发布管理员 */
    private Long publisherId;

    /** 创建时间 */
    private LocalDateTime createdAt;

    /** 最后修改时间 */
    private LocalDateTime updatedAt;

}