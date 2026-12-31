package com.campus.trade.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;
import java.time.LocalDateTime;

/**
 * 用户（t_user）
 */
@Data
@TableName("t_user")
public class User {

    /** 用户主键，自增 */
    @TableId(value = "user_id", type = IdType.AUTO)
    private Long userId;

    /** 学号，实名认证后唯一 */
    private String studentNo;

    /** 昵称，可重复 */
    private String nickname;

    /** 手机号 */
    private String phone;

    /** 头像 OSS 地址 */
    private String avatarUrl;

    /** 口令摘要（BCrypt），不存明文 */
    private String passwordHash;

    /** 角色：1 买家 2 卖家 9 管理员 */
    private Integer role;

    /** 当前信用分，初值 100 */
    private Integer creditScore;

    /** 信用等级：1 优秀 2 良好 3 一般 4 受限 */
    private Integer creditLevel;

    /** 实名状态：0 未认证 1 审核中 2 已通过 3 已驳回 */
    private Integer authStatus;

    /** 账号状态：0 正常 1 已封禁 2 已注销 */
    private Integer status;

    /** 钱包余额（元），用于租借租金与押金在线结算 */
    private java.math.BigDecimal balance;

    /** 创建时间 */
    private LocalDateTime createdAt;

    /** 最后修改时间 */
    private LocalDateTime updatedAt;

    /** 是否已毕业（按学号推导，非数据库字段；已毕业账号仅可浏览） */
    @TableField(exist = false)
    private Boolean graduated;

}