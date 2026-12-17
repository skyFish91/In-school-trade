package com.campus.trade.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public class AuthDto {

    public record RegisterReq(
            @NotBlank(message = "学号不能为空")
            @Pattern(regexp = "\\d{8,12}", message = "学号须为 8-12 位数字")
            String studentNo,

            @NotBlank(message = "昵称不能为空")
            @Size(max = 32, message = "昵称最长 32 字")
            String nickname,

            @NotBlank(message = "手机号不能为空")
            @Pattern(regexp = "1\\d{10}", message = "手机号格式不正确")
            String phone,

            @NotBlank(message = "密码不能为空")
            @Size(min = 6, max = 32, message = "密码长度 6-32 位")
            String password,

            /** 历史字段：早期版本的买卖身份选择，现已忽略（所有账号都可买可卖） */
            Integer role,

            /** 注册时同步提交的实名信息（可选：填了就走 AI 实名审核） */
            @Size(max = 32, message = "真实姓名最长 32 字")
            String realName,

            /** 证件照 / 学生证照片地址（注册时随实名信息一起提交） */
            @Size(max = 255, message = "证件照地址过长")
            String cardImageUrl
    ) {}

    public record LoginReq(
            @NotBlank(message = "账号不能为空") String account,
            @NotBlank(message = "密码不能为空") String password
    ) {}

    public record RealnameReq(
            @NotBlank(message = "真实姓名不能为空") String realName,
            @NotBlank(message = "学号不能为空") String studentNo,
            @NotBlank(message = "证件照不能为空") String cardImageUrl
    ) {}

    public record PasswordReq(
            @NotBlank(message = "原密码不能为空") String oldPassword,
            @NotBlank(message = "新密码不能为空")
            @Size(min = 6, max = 32, message = "密码长度 6-32 位") String newPassword
    ) {}

    public record ProfileReq(String nickname, String avatarUrl) {}
}
